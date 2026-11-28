package com.shop.service;

import com.shop.dao.*;
import com.shop.model.*;
import com.shop.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class SalesService {
    private InvoiceDao invoiceDao = new InvoiceDao();
    private InvoiceItemDao invoiceItemDao = new InvoiceItemDao();
    private ProductDao productDao = new ProductDao();
    private StockMovementDao stockMovementDao = new StockMovementDao();
    private ReturnInvoiceDao returnInvoiceDao = new ReturnInvoiceDao();
    private ReturnInvoiceItemDao returnInvoiceItemDao = new ReturnInvoiceItemDao();
    private PaymentDao paymentDao = new PaymentDao();
    private InventoryBatchDao inventoryBatchDao = new InventoryBatchDao();
    private OrderDao orderDao = new OrderDao();
    private OrderItemDao orderItemDao = new OrderItemDao();

    private long calculateFifoCostAndDeductBatches(Connection conn, int productId, int qtyToSell) throws SQLException {
        if (qtyToSell <= 0) return 0;

        List<InventoryBatch> batches = inventoryBatchDao.findAvailableBatchesByProductId(conn, productId);
        InventoryService inventoryService = new InventoryService(pid -> batches);
        List<BatchAllocation> allocations = inventoryService.allocateFIFO(productId, qtyToSell, null);

        long totalCost = 0;
        int totalAllocatedQty = 0;

        for (BatchAllocation alloc : allocations) {
            totalCost += alloc.getQty() * alloc.getCostPrice();
            totalAllocatedQty += alloc.getQty();

            // Cập nhật trừ tồn kho của lô
            for (InventoryBatch b : batches) {
                if (b.getId() == alloc.getBatchId()) {
                    int remaining = b.getQtyRemaining() - alloc.getQty();
                    inventoryBatchDao.updateQtyRemaining(conn, alloc.getBatchId(), remaining);
                    b.setQtyRemaining(Math.max(0, remaining));
                    break;
                }
            }
        }

        if (allocations.isEmpty()) {
            InventoryBatch latest = inventoryBatchDao.findLatestBatchByProductId(conn, productId);
            return latest != null ? latest.getCostPrice() : 0;
        }

        return totalAllocatedQty > 0 ? (totalCost / totalAllocatedQty) : 0;
    }

    public void createInvoice(Invoice invoice, List<InvoiceItem> items) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false); // Begin transaction
            String currentTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
            if (invoice.getCode() == null || invoice.getCode().trim().isEmpty()) {
                invoice.setCode("HD" + new SimpleDateFormat("yyMMddHHmmss").format(new Date()));
            }
            if (invoice.getInvoiceDate() == null || invoice.getInvoiceDate().trim().isEmpty()) {
                invoice.setInvoiceDate(currentTime);
            }

            // 1. Insert invoice
            invoiceDao.insert(conn, invoice);
            for (InvoiceItem item : items) {
                item.setInvoiceId(invoice.getId());
                
                long costPrice = calculateFifoCostAndDeductBatches(conn, item.getProductId(), (int) item.getQty());
                item.setCostPrice(costPrice);
                
                // Update stock
                productDao.decreaseStock(conn, item.getProductId(), item.getQty());
                
                // Log movement
                StockMovement movement = new StockMovement();
                movement.setProductId(item.getProductId());
                movement.setType("OUT");
                movement.setQtyChange(-item.getQty());
                movement.setStockAfter(0); // Minimal impl
                movement.setRefType("INVOICE");
                movement.setRefId(invoice.getId());
                movement.setCreatedAt(currentTime);
                stockMovementDao.insert(conn, movement);
            }
            invoiceItemDao.insertAll(conn, items);

            // Ghi nhận thanh toán tại quầy vào bảng payments nếu khách có trả tiền
            if (invoice.getPaid() > 0) {
                Payment payment = new Payment();
                payment.setInvoiceId(invoice.getId());
                payment.setAmount(Math.min(invoice.getPaid(), invoice.getTotal()));
                payment.setPaymentDate(currentTime);
                payment.setNote("Thanh toán tại quầy HĐ " + invoice.getCode());
                payment.setPaymentType("POS_PAYMENT");
                paymentDao.insert(conn, payment);
            }

            conn.commit();
        } catch (SQLException e) {
            if (conn != null) {
                conn.rollback();
            }
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    public void createOrder(com.shop.model.Order order, List<com.shop.model.OrderItem> items, long depositAmount) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            String currentTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
            if (order.getCode() == null || order.getCode().trim().isEmpty()) {
                order.setCode("DH" + new SimpleDateFormat("yyMMddHHmmss").format(new Date()) + String.format("%03d", (int)(System.currentTimeMillis() % 1000)));
            }
            if (order.getOrderDate() == null || order.getOrderDate().trim().isEmpty()) {
                order.setOrderDate(currentTime);
            }

            long deposit = Math.max(0, depositAmount);
            order.setDeposit(deposit);
            order.setStatus("PENDING");

            // Kiểm tra tồn kho khả dụng TRƯỚC khi lưu
            for (com.shop.model.OrderItem item : items) {
                double available = productDao.getAvailableQty(conn, item.getProductId());
                if (item.getQty() > available) {
                    Product p = productDao.getById(conn, item.getProductId());
                    String name = p != null ? p.getName() : "Sản phẩm #" + item.getProductId();
                    throw new IllegalStateException("Sản phẩm \"" + name + "\" không đủ tồn kho khả dụng. " +
                            "Cần: " + item.getQty() + ", Có thể đặt: " + (int) available);
                }
            }

            orderDao.insert(conn, order);

            for (com.shop.model.OrderItem item : items) {
                item.setOrderId(order.getId());
                productDao.increaseReservedQty(conn, item.getProductId(), item.getQty());
            }
            orderItemDao.insertAll(conn, items);

            if (deposit > 0) {
                Payment payment = new Payment();
                payment.setOrderId(order.getId());
                payment.setAmount(deposit);
                payment.setPaymentDate(currentTime);
                payment.setNote("Tiền cọc đặt hàng " + order.getCode());
                payment.setPaymentType("DEPOSIT");
                paymentDao.insert(conn, payment);
            }

            conn.commit();
        } catch (SQLException | IllegalStateException e) {
            if (conn != null) conn.rollback();
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    public void createOrder(Invoice invoice, List<InvoiceItem> items) throws SQLException {
        createOrder(invoice, items, 0L);
    }

    public void createOrder(Invoice invoice, List<InvoiceItem> items, long depositAmount) throws SQLException {
        com.shop.model.Order order = new com.shop.model.Order();
        order.setCode(invoice.getCode());
        order.setCustomerId(invoice.getCustomerId());
        order.setOrderDate(invoice.getInvoiceDate());
        order.setDeliveryDate(invoice.getDeliveryDate());
        order.setSubtotal(invoice.getSubtotal());
        order.setDiscountPct(invoice.getDiscountPct());
        order.setDiscountAmt(invoice.getDiscountAmt());
        order.setTotal(invoice.getTotal());

        List<com.shop.model.OrderItem> orderItems = new ArrayList<>();
        for (InvoiceItem ii : items) {
            com.shop.model.OrderItem oi = new com.shop.model.OrderItem(ii.getProductId(), ii.getQty(), ii.getSalePrice(), ii.getAmount());
            orderItems.add(oi);
        }

        createOrder(order, orderItems, depositAmount);
        invoice.setId(order.getId());
        invoice.setCode(order.getCode());
        invoice.setPaid(order.getDeposit());
        invoice.setDebt(order.getTotal() - order.getDeposit());
        invoice.setStatus(order.getStatus());
    }

    public Invoice completeOrder(int orderId) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            com.shop.model.Order order = orderDao.findById(conn, orderId);
            if (order == null) throw new IllegalArgumentException("Đơn hàng #" + orderId + " không tồn tại.");
            if (!"PENDING".equals(order.getStatus()))
                throw new IllegalArgumentException("Chỉ hoàn thành đơn PENDING. Trạng thái hiện tại: " + order.getStatus());

            List<com.shop.model.OrderItem> items = orderItemDao.findByOrderId(conn, orderId);
            String currentTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

            // 1. Tạo hóa đơn mới từ đơn đặt hàng
            Invoice invoice = new Invoice();
            invoice.setCode("HD" + new SimpleDateFormat("yyMMddHHmmss").format(new Date()) + String.format("%03d", (int)(System.currentTimeMillis() % 1000)));
            invoice.setCustomerId(order.getCustomerId());
            invoice.setInvoiceDate(currentTime);
            invoice.setSubtotal(order.getSubtotal());
            invoice.setDiscountPct(order.getDiscountPct());
            invoice.setDiscountAmt(order.getDiscountAmt());
            invoice.setTotal(order.getTotal());
            invoice.setPaid(order.getDeposit());
            long debt = Math.max(0, order.getTotal() - order.getDeposit());
            invoice.setDebt(debt);
            invoice.setStatus(debt <= 0 ? "PAID" : "PARTIAL");
            invoice.setDeliveryDate(order.getDeliveryDate());
            invoice.setOrderId(order.getId());

            invoiceDao.insert(conn, invoice);

            // 2. Chuyển chi tiết đơn hàng sang chi tiết hóa đơn & trừ kho
            List<InvoiceItem> invoiceItems = new ArrayList<>();
            for (com.shop.model.OrderItem item : items) {
                long costPrice = calculateFifoCostAndDeductBatches(conn, item.getProductId(), item.getQty());

                InvoiceItem ii = new InvoiceItem();
                ii.setInvoiceId(invoice.getId());
                ii.setProductId(item.getProductId());
                ii.setQty(item.getQty());
                ii.setSalePrice(item.getSalePrice());
                ii.setAmount(item.getAmount());
                ii.setCostPrice(costPrice);
                invoiceItems.add(ii);

                productDao.decreaseStock(conn, item.getProductId(), item.getQty());
                productDao.decreaseReservedQty(conn, item.getProductId(), item.getQty());

                StockMovement movement = new StockMovement();
                movement.setProductId(item.getProductId());
                movement.setType("OUT");
                movement.setQtyChange(-item.getQty());
                movement.setStockAfter(0);
                movement.setRefType("ORDER");
                movement.setRefId(orderId);
                movement.setCreatedAt(currentTime);
                stockMovementDao.insert(conn, movement);
            }
            invoiceItemDao.insertAll(conn, invoiceItems);

            // 3. Cập nhật các bản ghi thanh toán đặt cọc sang invoice_id này
            try (PreparedStatement updatePaymentStmt = conn.prepareStatement("UPDATE payments SET invoice_id = ? WHERE order_id = ?")) {
                updatePaymentStmt.setInt(1, invoice.getId());
                updatePaymentStmt.setInt(2, orderId);
                updatePaymentStmt.executeUpdate();
            }

            // 4. Cập nhật trạng thái đơn hàng sang COMPLETED
            orderDao.updateStatus(conn, orderId, "COMPLETED");

            conn.commit();
            return invoice;
        } catch (SQLException | IllegalArgumentException e) {
            if (conn != null) conn.rollback();
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    public void cancelOrder(int orderId) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            com.shop.model.Order order = orderDao.findById(conn, orderId);
            if (order == null) throw new IllegalArgumentException("Đơn hàng #" + orderId + " không tồn tại.");
            if (!"PENDING".equals(order.getStatus()))
                throw new IllegalArgumentException("Chỉ hủy đơn PENDING. Trạng thái hiện tại: " + order.getStatus());

            List<com.shop.model.OrderItem> items = orderItemDao.findByOrderId(conn, orderId);
            for (com.shop.model.OrderItem item : items) {
                productDao.decreaseReservedQty(conn, item.getProductId(), item.getQty());
            }

            orderDao.updateStatus(conn, orderId, "CANCELLED");
            conn.commit();
        } catch (SQLException | IllegalArgumentException e) {
            if (conn != null) conn.rollback();
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    public void processReturn(ReturnInvoice returnInvoice, List<ReturnInvoiceItem> items) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            String currentTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
            if (returnInvoice.getReturnDate() == null) {
                returnInvoice.setReturnDate(currentTime);
            }
            returnInvoice.setStatus("COMPLETED");
            returnInvoiceDao.insert(conn, returnInvoice);

            for (ReturnInvoiceItem item : items) {
                item.setReturnInvoiceId(returnInvoice.getId());
                returnInvoiceItemDao.insert(conn, item);

                // Increase stock
                productDao.increaseStock(conn, item.getProductId(), item.getReturnQty());

                // Return quantity to latest batch if exists
                InventoryBatch latestBatch = inventoryBatchDao.findLatestBatchByProductId(conn, item.getProductId());
                if (latestBatch != null) {
                    inventoryBatchDao.updateQtyRemaining(conn, latestBatch.getId(), latestBatch.getQtyRemaining() + (int) item.getReturnQty());
                }

                // Log movement
                StockMovement movement = new StockMovement();
                movement.setProductId(item.getProductId());
                movement.setType("RETURN");
                movement.setQtyChange(item.getReturnQty());
                movement.setStockAfter(0); // Minimal impl
                movement.setRefType("RETURN");
                movement.setRefId(returnInvoice.getId());
                movement.setCreatedAt(currentTime);
                stockMovementDao.insert(conn, movement);
            }
            
            // Cập nhật công nợ hóa đơn gốc (giảm nợ nếu có)
            long refundAmount = returnInvoice.getTotalRefund() - returnInvoice.getReturnFee();
            if (refundAmount > 0) {
                String query = "UPDATE invoices SET debt = MAX(0, debt - ?) WHERE id = ?";
                try (java.sql.PreparedStatement pstmt = conn.prepareStatement(query)) {
                    pstmt.setLong(1, refundAmount);
                    pstmt.setInt(2, returnInvoice.getInvoiceId());
                    pstmt.executeUpdate();
                }
            }
            conn.commit();
        } catch (SQLException e) {
            if (conn != null) conn.rollback();
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    public void cancelReturnInvoice(int returnInvoiceId) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            ReturnInvoice returnInvoice = returnInvoiceDao.findById(returnInvoiceId);
            if (returnInvoice == null) {
                throw new IllegalArgumentException("Không tìm thấy phiếu trả hàng ID = " + returnInvoiceId);
            }
            if ("CANCELED".equalsIgnoreCase(returnInvoice.getStatus()) || "CANCELLED".equalsIgnoreCase(returnInvoice.getStatus())) {
                throw new IllegalArgumentException("Phiếu trả hàng này đã bị hủy trước đó.");
            }

            String currentTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

            // 1. Cập nhật trạng thái phiếu trả thành CANCELED và lưu thời gian hủy
            returnInvoiceDao.updateStatus(conn, returnInvoiceId, "CANCELED", currentTime);

            // 2. Thu hồi tồn kho đã cộng khi trả hàng
            List<ReturnInvoiceItem> items = returnInvoiceItemDao.findByReturnInvoiceId(conn, returnInvoiceId);
            for (ReturnInvoiceItem item : items) {
                productDao.decreaseStock(conn, item.getProductId(), item.getReturnQty());

                // Ghi nhận biến động kho hủy trả hàng
                StockMovement movement = new StockMovement();
                movement.setProductId(item.getProductId());
                movement.setType("RETURN_CANCEL");
                movement.setQtyChange(-item.getReturnQty());
                movement.setStockAfter(0);
                movement.setRefType("RETURN_CANCEL");
                movement.setRefId(returnInvoiceId);
                movement.setCreatedAt(currentTime);
                movement.setNote("Hủy phiếu trả hàng " + returnInvoice.getCode());
                stockMovementDao.insert(conn, movement);
            }

            // 3. Khôi phục lại công nợ hóa đơn gốc (cộng lại nợ tương ứng với số tiền hoàn)
            long refundAmount = returnInvoice.getTotalRefund() - returnInvoice.getReturnFee();
            if (refundAmount > 0) {
                String query = "UPDATE invoices SET debt = debt + ? WHERE id = ?";
                try (java.sql.PreparedStatement pstmt = conn.prepareStatement(query)) {
                    pstmt.setLong(1, refundAmount);
                    pstmt.setInt(2, returnInvoice.getInvoiceId());
                    pstmt.executeUpdate();
                }
            }

            conn.commit();
        } catch (SQLException | IllegalArgumentException e) {
            if (conn != null) conn.rollback();
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }
}
