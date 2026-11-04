package com.shop.dao;

import com.shop.model.CustomerLedgerEntry;
import com.shop.model.CustomerLedgerSummary;
import com.shop.model.common.PageResult;
import com.shop.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * DAO truy vấn Sổ nợ và lịch sử giao dịch công nợ của khách hàng.
 */
public class CustomerLedgerDao {

    /**
     * Lấy tóm tắt công nợ khách hàng (Tổng mua, Tổng trả hàng, Tổng đã thanh toán, Công nợ hiện tại).
     *
     * @param customerId ID khách hàng
     * @return CustomerLedgerSummary
     * @throws SQLException khi có lỗi truy vấn cơ sở dữ liệu
     */
    public CustomerLedgerSummary getSummary(int customerId) throws SQLException {
        String sqlSales = "SELECT COALESCE(SUM(total), 0) FROM invoices WHERE customer_id = ? AND status != 'CANCELLED' AND status != 'Đã hủy'";
        String sqlReturns = "SELECT COALESCE(SUM(total_refund - return_fee), 0) FROM return_invoices WHERE customer_id = ? AND status != 'CANCELED' AND status != 'CANCELLED' AND status != 'Đã hủy'";
        String sqlPaid = "SELECT COALESCE(SUM(p.amount), 0) FROM payments p JOIN invoices i ON p.invoice_id = i.id WHERE i.customer_id = ? AND p.status = 'ACTIVE'";

        long totalSales = 0;
        long totalReturns = 0;
        long totalPaid = 0;

        try (Connection conn = DBConnection.getConnection()) {
            try (PreparedStatement pstmt = conn.prepareStatement(sqlSales)) {
                pstmt.setInt(1, customerId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        totalSales = rs.getLong(1);
                    }
                }
            }

            try (PreparedStatement pstmt = conn.prepareStatement(sqlReturns)) {
                pstmt.setInt(1, customerId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        totalReturns = rs.getLong(1);
                    }
                }
            }

            try (PreparedStatement pstmt = conn.prepareStatement(sqlPaid)) {
                pstmt.setInt(1, customerId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        totalPaid = rs.getLong(1);
                    }
                }
            }
        }

        long netDebt = totalSales - totalReturns - totalPaid;
        return new CustomerLedgerSummary(totalSales, totalReturns, totalPaid, netDebt);
    }

    /**
     * Lấy danh sách giao dịch công nợ phân trang của khách hàng với số dư lũy kế (balance) chính xác.
     *
     * @param customerId ID khách hàng
     * @param page       Số trang (1-based)
     * @param pageSize   Kích thước trang
     * @return PageResult chứa danh sách CustomerLedgerEntry
     * @throws SQLException khi có lỗi truy vấn cơ sở dữ liệu
     */
    public PageResult<CustomerLedgerEntry> findPagedByCustomerId(int customerId, int page, int pageSize) throws SQLException {
        int validPage = Math.max(1, page);
        int validPageSize = Math.max(1, pageSize);

        String sqlUnion =
                "SELECT trans_date, type, type_display, doc_code, doc_id, debit, credit, note FROM (" +
                "  SELECT i.invoice_date AS trans_date, 'INVOICE' AS type, 'Hóa đơn' AS type_display, i.code AS doc_code, i.id AS doc_id, i.total AS debit, 0 AS credit, ('Bán hàng theo HĐ ' || i.code) AS note " +
                "  FROM invoices i WHERE i.customer_id = ? AND i.status != 'CANCELLED' AND i.status != 'Đã hủy' " +
                "  UNION ALL " +
                "  SELECT ri.return_date AS trans_date, 'RETURN' AS type, 'Trả hàng' AS type_display, ri.code AS doc_code, ri.id AS doc_id, 0 AS debit, (ri.total_refund - ri.return_fee) AS credit, ('Trả hàng theo phiếu ' || ri.code) AS note " +
                "  FROM return_invoices ri WHERE ri.customer_id = ? AND ri.status != 'CANCELED' AND ri.status != 'CANCELLED' AND ri.status != 'Đã hủy' " +
                "  UNION ALL " +
                "  SELECT p.payment_date AS trans_date, 'PAYMENT' AS type, 'Thu nợ' AS type_display, ('PT-' || p.id) AS doc_code, p.invoice_id AS doc_id, 0 AS debit, p.amount AS credit, ('Thu nợ hóa đơn ' || i.code || CASE WHEN p.note IS NOT NULL AND p.note != '' THEN ' (' || p.note || ')' ELSE '' END) AS note " +
                "  FROM payments p JOIN invoices i ON p.invoice_id = i.id WHERE i.customer_id = ? AND p.status = 'ACTIVE' " +
                ") " +
                "ORDER BY trans_date ASC, doc_id ASC";

        List<CustomerLedgerEntry> allEntries = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sqlUnion)) {
            pstmt.setInt(1, customerId);
            pstmt.setInt(2, customerId);
            pstmt.setInt(3, customerId);

            try (ResultSet rs = pstmt.executeQuery()) {
                long runningBalance = 0;
                while (rs.next()) {
                    String transDate = rs.getString("trans_date");
                    String type = rs.getString("type");
                    String typeDisplay = rs.getString("type_display");
                    String docCode = rs.getString("doc_code");
                    int docId = rs.getInt("doc_id");
                    long debit = rs.getLong("debit");
                    long credit = rs.getLong("credit");
                    String note = rs.getString("note");

                    runningBalance += (debit - credit);

                    CustomerLedgerEntry entry = new CustomerLedgerEntry(
                            transDate,
                            type,
                            typeDisplay,
                            docCode,
                            docId,
                            debit,
                            credit,
                            runningBalance,
                            note
                    );
                    allEntries.add(entry);
                }
            }
        }

        int totalItems = allEntries.size();
        int fromIndex = (validPage - 1) * validPageSize;

        List<CustomerLedgerEntry> pagedItems;
        if (fromIndex >= totalItems) {
            pagedItems = Collections.emptyList();
        } else {
            int toIndex = Math.min(fromIndex + validPageSize, totalItems);
            pagedItems = new ArrayList<>(allEntries.subList(fromIndex, toIndex));
        }

        return new PageResult<>(pagedItems, validPage, validPageSize, totalItems);
    }
}
