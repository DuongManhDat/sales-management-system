package com.shop.dao;

import com.shop.infra.db.SchemaInitializer;
import com.shop.model.CustomerLedgerEntry;
import com.shop.model.CustomerLedgerSummary;
import com.shop.model.common.PageResult;
import com.shop.util.DBConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class CustomerLedgerDaoTest {

    private CustomerLedgerDao customerLedgerDao;

    @BeforeEach
    void setUp() throws SQLException {
        System.setProperty("db.url", "jdbc:sqlite::memory:");
        SchemaInitializer.initialize();

        customerLedgerDao = new CustomerLedgerDao();
        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM payments");
            stmt.executeUpdate("DELETE FROM return_invoice_items");
            stmt.executeUpdate("DELETE FROM return_invoices");
            stmt.executeUpdate("DELETE FROM invoice_items");
            stmt.executeUpdate("DELETE FROM invoices");
            stmt.executeUpdate("DELETE FROM customers");
        }
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("db.url");
    }

    @Test
    void testCustomerLedgerSummaryAndPagedEntries() throws SQLException {
        int customerId = 101;

        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            // Thêm khách hàng
            stmt.executeUpdate("INSERT INTO customers (id, code, name, phone, created_at) " +
                    "VALUES (" + customerId + ", 'KH101', 'Nguyen Van Test', '0912345678', '2026-11-01')");

            // 1. Thêm 1 hóa đơn 1.000.000 đ
            stmt.executeUpdate("INSERT INTO invoices (id, code, customer_id, subtotal, total, paid, debt, status, invoice_date) " +
                    "VALUES (10, 'HD-001', " + customerId + ", 1000000, 1000000, 0, 1000000, 'COMPLETED', '2026-11-01 09:00:00')");

            // 2. Thêm 1 phiếu trả hàng 300.000 đ (total_refund = 300.000, return_fee = 0)
            stmt.executeUpdate("INSERT INTO return_invoices (id, code, invoice_id, customer_id, return_date, total_refund, return_fee, status) " +
                    "VALUES (20, 'TH-001', 10, " + customerId + ", '2026-11-02 10:00:00', 300000, 0, 'COMPLETED')");

            // 3. Thêm 1 payment 200.000 đ
            stmt.executeUpdate("INSERT INTO payments (id, invoice_id, amount, payment_date, note, status, payment_type) " +
                    "VALUES (30, 10, 200000, '2026-11-03 14:00:00', 'Thu tiền mặt', 'ACTIVE', 'PAYMENT')");
        }

        // Kiểm tra Summary
        CustomerLedgerSummary summary = customerLedgerDao.getSummary(customerId);
        assertNotNull(summary);
        assertEquals(1000000L, summary.getTotalSales());
        assertEquals(300000L, summary.getTotalReturns());
        assertEquals(200000L, summary.getTotalPaid());
        assertEquals(500000L, summary.getNetDebt());

        // Kiểm tra danh sách sổ nợ phân trang (trang 1, kích thước 10)
        PageResult<CustomerLedgerEntry> result = customerLedgerDao.findPagedByCustomerId(customerId, 1, 10);
        assertNotNull(result);
        assertEquals(3, result.getTotalItems());
        assertEquals(3, result.getItems().size());

        // Dòng 1: Hóa đơn
        CustomerLedgerEntry entry1 = result.getItems().get(0);
        assertEquals("2026-11-01 09:00:00", entry1.getTransactionDate());
        assertEquals("INVOICE", entry1.getType());
        assertEquals("Hóa đơn", entry1.getTypeDisplay());
        assertEquals("HD-001", entry1.getDocCode());
        assertEquals(10, entry1.getDocId());
        assertEquals(1000000L, entry1.getDebit());
        assertEquals(0L, entry1.getCredit());
        assertEquals(1000000L, entry1.getBalance());

        // Dòng 2: Trả hàng
        CustomerLedgerEntry entry2 = result.getItems().get(1);
        assertEquals("2026-11-02 10:00:00", entry2.getTransactionDate());
        assertEquals("RETURN", entry2.getType());
        assertEquals("Trả hàng", entry2.getTypeDisplay());
        assertEquals("TH-001", entry2.getDocCode());
        assertEquals(20, entry2.getDocId());
        assertEquals(0L, entry2.getDebit());
        assertEquals(300000L, entry2.getCredit());
        assertEquals(700000L, entry2.getBalance());

        // Dòng 3: Thu nợ / Thanh toán
        CustomerLedgerEntry entry3 = result.getItems().get(2);
        assertEquals("2026-11-03 14:00:00", entry3.getTransactionDate());
        assertEquals("PAYMENT", entry3.getType());
        assertEquals("Thu nợ", entry3.getTypeDisplay());
        assertEquals("PT-30", entry3.getDocCode());
        assertEquals(10, entry3.getDocId());
        assertEquals(0L, entry3.getDebit());
        assertEquals(200000L, entry3.getCredit());
        assertEquals(500000L, entry3.getBalance());
    }
}
