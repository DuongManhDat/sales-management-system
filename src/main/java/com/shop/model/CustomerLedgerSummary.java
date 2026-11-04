package com.shop.model;

/**
 * Model chứa thông tin tóm tắt công nợ khách hàng (Customer Ledger Summary).
 */
public class CustomerLedgerSummary {
    private long totalSales;
    private long totalReturns;
    private long totalPaid;
    private long netDebt;

    public CustomerLedgerSummary() {
    }

    public CustomerLedgerSummary(long totalSales, long totalReturns, long totalPaid, long netDebt) {
        this.totalSales = totalSales;
        this.totalReturns = totalReturns;
        this.totalPaid = totalPaid;
        this.netDebt = netDebt;
    }

    public long getTotalSales() {
        return totalSales;
    }

    public void setTotalSales(long totalSales) {
        this.totalSales = totalSales;
    }

    public long getTotalReturns() {
        return totalReturns;
    }

    public void setTotalReturns(long totalReturns) {
        this.totalReturns = totalReturns;
    }

    public long getTotalPaid() {
        return totalPaid;
    }

    public void setTotalPaid(long totalPaid) {
        this.totalPaid = totalPaid;
    }

    public long getNetDebt() {
        return netDebt;
    }

    public void setNetDebt(long netDebt) {
        this.netDebt = netDebt;
    }
}
