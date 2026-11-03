package com.shop.dao;

import com.shop.infra.db.SchemaInitializer;
import com.shop.model.ReturnInvoice;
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

public class ReturnInvoiceDaoCustomerTest {

    private ReturnInvoiceDao returnInvoiceDao;

    @BeforeEach
    void setUp() throws SQLException {
        System.setProperty("db.url", "jdbc:sqlite::memory:");
        SchemaInitializer.initialize();

        returnInvoiceDao = new ReturnInvoiceDao();
        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM return_invoice_items");
            stmt.executeUpdate("DELETE FROM return_invoices");
        }
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("db.url");
    }

    @Test
    void testFindPagedByCustomerId() throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("INSERT INTO customers (id, code, name, phone, created_at) VALUES (999, 'KH999', 'Nguyen Van A', '0901234567', '2026-11-01')");
            stmt.executeUpdate("INSERT INTO customers (id, code, name, phone, created_at) VALUES (888, 'KH888', 'Tran Van B', '0907654321', '2026-11-01')");
            stmt.executeUpdate("INSERT INTO invoices (id, code, customer_id, subtotal, total, paid, debt, status, invoice_date) " +
                    "VALUES (1, 'HD001', 999, 500000, 500000, 500000, 0, 'COMPLETED', '2026-11-01 10:00:00')");

            ReturnInvoice ri1 = new ReturnInvoice();
            ri1.setCode("TH-TEST-001");
            ri1.setInvoiceId(1);
            ri1.setCustomerId(999);
            ri1.setReturnDate("2026-11-03 10:00:00");
            ri1.setTotalRefund(50000);
            ri1.setReturnFee(0);
            ri1.setStatus("COMPLETED");
            returnInvoiceDao.insert(conn, ri1);

            ReturnInvoice ri2 = new ReturnInvoice();
            ri2.setCode("TH-TEST-002");
            ri2.setInvoiceId(1);
            ri2.setCustomerId(999);
            ri2.setReturnDate("2026-11-03 11:00:00");
            ri2.setTotalRefund(100000);
            ri2.setReturnFee(5000);
            ri2.setStatus("CANCELED");
            returnInvoiceDao.insert(conn, ri2);

            ReturnInvoice ri3 = new ReturnInvoice();
            ri3.setCode("TH-TEST-003");
            ri3.setInvoiceId(1);
            ri3.setCustomerId(888);
            ri3.setReturnDate("2026-11-03 12:00:00");
            ri3.setTotalRefund(20000);
            ri3.setReturnFee(0);
            ri3.setStatus("COMPLETED");
            returnInvoiceDao.insert(conn, ri3);
        }

        PageResult<ReturnInvoice> result = returnInvoiceDao.findPagedByCustomerId(999, 1, 10);
        assertNotNull(result);
        assertEquals(2, result.getTotalItems());
        assertEquals(2, result.getItems().size());
        assertEquals("TH-TEST-002", result.getItems().get(0).getCode());

        // Test filter status
        PageResult<ReturnInvoice> completedOnly = returnInvoiceDao.findPagedByCustomerId(999, null, null, null, "COMPLETED", 1, 10);
        assertEquals(1, completedOnly.getTotalItems());
        assertEquals("TH-TEST-001", completedOnly.getItems().get(0).getCode());

        // Test filter returnCode
        PageResult<ReturnInvoice> codeFilter = returnInvoiceDao.findPagedByCustomerId(999, "002", null, null, null, 1, 10);
        assertEquals(1, codeFilter.getTotalItems());
        assertEquals("TH-TEST-002", codeFilter.getItems().get(0).getCode());

        // Test filter invoiceCode
        PageResult<ReturnInvoice> invoiceCodeFilter = returnInvoiceDao.findPagedByCustomerId(999, null, "HD001", null, null, 1, 10);
        assertEquals(2, invoiceCodeFilter.getTotalItems());
    }
}

