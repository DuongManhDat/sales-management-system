package com.shop.model;

/**
 * Model đại diện cho một dòng phát sinh trong Sổ nợ khách hàng (Customer Ledger).
 */
public class CustomerLedgerEntry {
    private String transactionDate;
    private String type;
    private String typeDisplay;
    private String docCode;
    private int docId;
    private long debit;
    private long credit;
    private long balance;
    private String note;

    public CustomerLedgerEntry() {
    }

    public CustomerLedgerEntry(String transactionDate, String type, String typeDisplay, String docCode,
                               int docId, long debit, long credit, long balance, String note) {
        this.transactionDate = transactionDate;
        this.type = type;
        this.typeDisplay = typeDisplay;
        this.docCode = docCode;
        this.docId = docId;
        this.debit = debit;
        this.credit = credit;
        this.balance = balance;
        this.note = note;
    }

    public String getTransactionDate() {
        return transactionDate;
    }

    public void setTransactionDate(String transactionDate) {
        this.transactionDate = transactionDate;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTypeDisplay() {
        return typeDisplay;
    }

    public void setTypeDisplay(String typeDisplay) {
        this.typeDisplay = typeDisplay;
    }

    public String getDocCode() {
        return docCode;
    }

    public void setDocCode(String docCode) {
        this.docCode = docCode;
    }

    public int getDocId() {
        return docId;
    }

    public void setDocId(int docId) {
        this.docId = docId;
    }

    public long getDebit() {
        return debit;
    }

    public void setDebit(long debit) {
        this.debit = debit;
    }

    public long getCredit() {
        return credit;
    }

    public void setCredit(long credit) {
        this.credit = credit;
    }

    public long getBalance() {
        return balance;
    }

    public void setBalance(long balance) {
        this.balance = balance;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
