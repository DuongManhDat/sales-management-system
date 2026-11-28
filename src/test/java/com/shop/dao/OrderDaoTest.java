package com.shop.dao;

import com.shop.model.Customer;
import com.shop.model.Order;
import com.shop.model.OrderItem;
import com.shop.model.Product;
import com.shop.model.common.PageResult;
import com.shop.util.DBConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class OrderDaoTest {

    private OrderDao orderDao;
    private OrderItemDao orderItemDao;
    private CustomerDao customerDao;
    private ProductDao productDao;
    private int customerId;
    private int productId;
    private int unitId;

    @BeforeEach
    public void setUp() throws SQLException {
        orderDao = new OrderDao();
        orderItemDao = new OrderItemDao();
        customerDao = new CustomerDao();
        productDao = new ProductDao();

        com.shop.infra.db.SchemaInitializer.initialize();

        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM payments");
            stmt.executeUpdate("DELETE FROM return_invoice_items");
            stmt.executeUpdate("DELETE FROM return_invoices");
            stmt.executeUpdate("DELETE FROM invoice_items");
            stmt.executeUpdate("DELETE FROM invoices");
            stmt.executeUpdate("DELETE FROM order_items");
            stmt.executeUpdate("DELETE FROM orders");

            stmt.execute("INSERT OR IGNORE INTO units (name) VALUES ('Cái')");
            try (var rs = stmt.executeQuery("SELECT id FROM units WHERE name = 'Cái'")) {
                if (rs.next()) unitId = rs.getInt(1);
            }
        }

        Customer c = new Customer();
        c.setCode("KH_TEST_ORDER");
        c.setName("Khách Hàng Test Order");
        c.setPhone("0988776655");
        customerDao.insert(c);
        customerId = c.getId();

        try (Connection conn = DBConnection.getConnection()) {
            Product p = new Product();
            p.setCode("SP_TEST_ORD");
            p.setName("Sản phẩm đặt test");
            p.setUnitId(unitId);
            p.setSalePrice(20000);
            p.setStockQty(100);
            p.setReservedQty(0);
            productId = productDao.insert(conn, p);
        }
    }

    @AfterEach
    public void tearDown() throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM payments");
            stmt.executeUpdate("DELETE FROM return_invoice_items");
            stmt.executeUpdate("DELETE FROM return_invoices");
            stmt.executeUpdate("DELETE FROM invoice_items");
            stmt.executeUpdate("DELETE FROM invoices");
            stmt.executeUpdate("DELETE FROM order_items");
            stmt.executeUpdate("DELETE FROM orders");
            stmt.executeUpdate("DELETE FROM customers WHERE id = " + customerId);
            stmt.executeUpdate("DELETE FROM products WHERE id = " + productId);
        }
    }

    @Test
    public void testInsertAndFindOrder() throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Order o = new Order();
            o.setCode("DH_TEST_001");
            o.setCustomerId(customerId);
            o.setOrderDate("2026-11-24 10:00:00");
            o.setSubtotal(100000);
            o.setTotal(100000);
            o.setDeposit(30000);
            o.setStatus("PENDING");

            orderDao.insert(conn, o);
            assertTrue(o.getId() > 0);

            OrderItem item = new OrderItem(productId, 5, 20000, 100000);
            item.setOrderId(o.getId());
            orderItemDao.insertAll(conn, List.of(item));

            Order found = orderDao.findById(conn, o.getId());
            assertNotNull(found);
            assertEquals("DH_TEST_001", found.getCode());
            assertEquals("Khách Hàng Test Order", found.getCustomerName());
            assertEquals(30000, found.getDeposit());

            List<OrderItem> items = orderItemDao.findByOrderId(conn, o.getId());
            assertEquals(1, items.size());
            assertEquals(5, items.get(0).getQty());
            assertTrue(items.get(0).getProductCode().startsWith("HH"));

            // Test updateStatus
            orderDao.updateStatus(conn, o.getId(), "COMPLETED");
            Order updated = orderDao.findById(conn, o.getId());
            assertEquals("COMPLETED", updated.getStatus());
        }
    }

    @Test
    public void testFindPagedOrders() throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Order o1 = new Order("DH_PAGED_1", customerId, "2026-11-24 10:00:00", 50000, 0, 0, 50000, 10000, "PENDING");
            Order o2 = new Order("DH_PAGED_2", customerId, "2026-11-24 11:00:00", 80000, 0, 0, 80000, 0, "COMPLETED");
            orderDao.insert(conn, o1);
            orderDao.insert(conn, o2);
        }

        PageResult<Order> pendingOnly = orderDao.findPagedOrders(null, "PENDING", null, 1, 10);
        assertEquals(1, pendingOnly.getTotalItems());
        assertEquals("DH_PAGED_1", pendingOnly.getItems().get(0).getCode());

        PageResult<Order> all = orderDao.findPagedOrders(null, "ALL", null, 1, 10);
        assertEquals(2, all.getTotalItems());
    }
}
