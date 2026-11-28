package com.shop.service;

import com.shop.dao.*;
import com.shop.model.*;
import com.shop.util.DBConnection;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OrderServiceTest {

    private static SalesService salesService;
    private static ProductDao productDao;
    private static OrderDao orderDao;
    private static InvoiceDao invoiceDao;
    private static PaymentDao paymentDao;
    private static int defaultUnitId;

    @BeforeAll
    static void setupAll() throws Exception {
        System.setProperty("db.url", "jdbc:sqlite::memory:");
        DBConnection.close();
        com.shop.infra.db.SchemaInitializer.initialize();
        salesService = new SalesService();
        productDao = new ProductDao();
        orderDao = new OrderDao();
        invoiceDao = new InvoiceDao();
        paymentDao = new PaymentDao();

        try (Connection conn = DBConnection.getConnection();
             var stmt = conn.createStatement()) {
            stmt.execute("INSERT OR IGNORE INTO units (name) VALUES ('Cái')");
            try (var rs = stmt.executeQuery("SELECT id FROM units WHERE name = 'Cái'")) {
                if (rs.next()) defaultUnitId = rs.getInt(1);
            }
        }
    }

    @AfterAll
    static void tearDownAll() {
        DBConnection.close();
    }

    private int insertTestProduct(String name, double stockQty) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Product p = new Product();
            p.setName(name);
            p.setUnitId(defaultUnitId);
            p.setSalePrice(100_000L);
            p.setStockQty(stockQty);
            return productDao.insert(conn, p);
        }
    }

    private int insertTestCustomer(String phone) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            try (var pstmt = conn.prepareStatement(
                    "INSERT OR IGNORE INTO customers (code, name, phone, created_at) VALUES (?,?,?,datetime('now'))",
                    java.sql.Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setString(1, "KH_" + phone);
                pstmt.setString(2, "Khach " + phone);
                pstmt.setString(3, phone);
                pstmt.executeUpdate();
                try (var rs = pstmt.getGeneratedKeys()) {
                    if (rs.next()) return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    @Test
    @org.junit.jupiter.api.Order(1)
    void createOrder_shouldIncreaseReservedQty() throws Exception {
        int productId = insertTestProduct("Áo Test", 10);
        int customerId = insertTestCustomer("0901000001");

        Order order = new Order();
        order.setCustomerId(customerId);
        order.setTotal(300_000L);
        order.setSubtotal(300_000L);
        order.setDeliveryDate("2026-10-20");

        OrderItem item = new OrderItem();
        item.setProductId(productId);
        item.setQty(3);
        item.setSalePrice(100_000L);
        item.setAmount(300_000L);

        salesService.createOrder(order, List.of(item), 0L);

        try (Connection conn = DBConnection.getConnection()) {
            double available = productDao.getAvailableQty(conn, productId);
            assertEquals(7.0, available, 0.001); // 10 - 3 = 7
        }
        Order saved = orderDao.findById(order.getId());
        assertNotNull(saved);
        assertEquals("PENDING", saved.getStatus());
    }

    @Test
    @org.junit.jupiter.api.Order(2)
    void createOrder_shouldFailWhenStockInsufficient() throws Exception {
        int productId = insertTestProduct("Quần Test", 2);
        int customerId = insertTestCustomer("0901000002");

        Order order = new Order();
        order.setCustomerId(customerId);
        order.setTotal(500_000L);
        order.setSubtotal(500_000L);
        order.setDeliveryDate("2026-10-21");

        OrderItem item = new OrderItem();
        item.setProductId(productId);
        item.setQty(5); // vượt quá tồn kho = 2
        item.setSalePrice(100_000L);
        item.setAmount(500_000L);

        assertThrows(IllegalStateException.class, () ->
                salesService.createOrder(order, List.of(item), 0L));
    }

    @Test
    @org.junit.jupiter.api.Order(3)
    void completeOrder_shouldDecreaseStockAndClearReservedAndCreateInvoice() throws Exception {
        int productId = insertTestProduct("Túi Test", 5);
        int customerId = insertTestCustomer("0901000003");

        Order order = new Order();
        order.setCustomerId(customerId);
        order.setTotal(200_000L);
        order.setSubtotal(200_000L);
        order.setDeliveryDate("2026-10-22");

        OrderItem item = new OrderItem();
        item.setProductId(productId);
        item.setQty(2);
        item.setSalePrice(100_000L);
        item.setAmount(200_000L);

        salesService.createOrder(order, List.of(item), 0L);
        Invoice generatedInvoice = salesService.completeOrder(order.getId());

        try (Connection conn = DBConnection.getConnection()) {
            Product p = productDao.getById(conn, productId);
            assertEquals(3.0, p.getStockQty(), 0.001); // 5 - 2 = 3
            assertEquals(0, p.getReservedQty());        // reserved giải phóng
        }
        assertEquals("COMPLETED", orderDao.findById(order.getId()).getStatus());
        assertNotNull(generatedInvoice);
        assertEquals("PARTIAL", generatedInvoice.getStatus()); // cọc 0 nên còn nợ = PARTIAL
        assertEquals(200_000L, generatedInvoice.getDebt());
    }

    @Test
    @org.junit.jupiter.api.Order(4)
    void cancelOrder_shouldReleaseReservedQty() throws Exception {
        int productId = insertTestProduct("Mũ Test", 8);
        int customerId = insertTestCustomer("0901000004");

        Order order = new Order();
        order.setCustomerId(customerId);
        order.setTotal(300_000L);
        order.setSubtotal(300_000L);
        order.setDeliveryDate("2026-10-23");

        OrderItem item = new OrderItem();
        item.setProductId(productId);
        item.setQty(3);
        item.setSalePrice(100_000L);
        item.setAmount(300_000L);

        salesService.createOrder(order, List.of(item), 0L);
        salesService.cancelOrder(order.getId());

        try (Connection conn = DBConnection.getConnection()) {
            double available = productDao.getAvailableQty(conn, productId);
            assertEquals(8.0, available, 0.001); // reserved giải phóng → available = 8
        }
        assertEquals("CANCELLED", orderDao.findById(order.getId()).getStatus());
    }

    @Test
    @org.junit.jupiter.api.Order(5)
    void createOrder_shouldRecordDepositPaymentAndTransferToInvoice() throws Exception {
        int productId = insertTestProduct("Kính Test", 10);
        int customerId = insertTestCustomer("0901000005");

        Order order = new Order();
        order.setCustomerId(customerId);
        order.setTotal(500_000L);
        order.setSubtotal(500_000L);
        order.setDeliveryDate("2026-10-25");

        OrderItem item = new OrderItem();
        item.setProductId(productId);
        item.setQty(2);
        item.setSalePrice(250_000L);
        item.setAmount(500_000L);

        salesService.createOrder(order, List.of(item), 200_000L);

        Order saved = orderDao.findById(order.getId());
        assertEquals(200_000L, saved.getDeposit());

        // Hoàn thành đơn đặt hàng, kiểm tra tiền cọc chuyển sang hóa đơn
        Invoice inv = salesService.completeOrder(order.getId());
        assertNotNull(inv);
        assertEquals(200_000L, inv.getPaid());
        assertEquals(300_000L, inv.getDebt());
        assertEquals("PARTIAL", inv.getStatus());

        List<Payment> payments = paymentDao.findByInvoiceId(inv.getId());
        assertEquals(1, payments.size());
        assertEquals(200_000L, payments.get(0).getAmount());
        assertEquals("DEPOSIT", payments.get(0).getPaymentType());
    }
}
