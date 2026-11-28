package com.shop.controller;

import com.shop.control.PaginationControl;
import com.shop.dao.CustomerLedgerDao;
import com.shop.dao.InvoiceDao;
import com.shop.dao.ReturnInvoiceDao;
import com.shop.model.Customer;
import com.shop.model.CustomerLedgerEntry;
import com.shop.model.CustomerLedgerSummary;
import com.shop.model.Invoice;
import com.shop.model.ReturnInvoice;
import com.shop.model.common.PageResult;
import com.shop.util.FormatterUtil;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;

public class CustomerDetailController {

    private static final Logger log = LoggerFactory.getLogger(CustomerDetailController.class);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private Label lblCustomerName;
    @FXML private Label lblCode;
    @FXML private Label lblPhone;
    @FXML private Label lblEmail;
    @FXML private Label lblDateOfBirth;
    @FXML private Label lblGender;
    @FXML private Label lblAddress;
    @FXML private Label lblStatus;
    @FXML private Label lblNote;
    
    // Stats Cards
    @FXML private Label lblTotalSales;
    @FXML private Label lblTotalReturns;
    @FXML private Label lblTotalDebt;

    // Sổ nợ & Dòng tiền (Customer Ledger)
    @FXML private TableView<CustomerLedgerEntry> ledgerTable;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerDate;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerType;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerDoc;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerDebit;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerCredit;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerBalance;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerNote;
    @FXML private PaginationControl ledgerPaginationControl;
    private int currentLedgerPage = 1;
    private static final int LEDGER_PAGE_SIZE = 8;

    private Customer currentCustomer;
    private CustomerLedgerDao customerLedgerDao;
    private ReturnInvoiceDao returnInvoiceDao;
    private InvoiceDao invoiceDao;

    private ObservableList<CustomerLedgerEntry> ledgerList;
    private Runnable onBackAction;
    private Runnable onEditAction;

    @FXML
    public void initialize() {
        customerLedgerDao = new CustomerLedgerDao();
        returnInvoiceDao = new ReturnInvoiceDao();
        invoiceDao = new InvoiceDao();

        ledgerList = FXCollections.observableArrayList();

        setupLedgerTable();
        ledgerPaginationControl.setPageSize(LEDGER_PAGE_SIZE);
        ledgerPaginationControl.setOnPageChangeListener(page -> {
            this.currentLedgerPage = page;
            loadCustomerLedger();
        });
    }

    public void initData(Customer customer, Runnable onBack, Runnable onEdit) {
        this.currentCustomer = customer;
        this.onBackAction = onBack;
        this.onEditAction = onEdit;

        populateCustomerInfo();
        this.currentLedgerPage = 1;
        loadCustomerSummary();
        loadCustomerLedger();
    }

    public void setCustomer(Customer customer) {
        this.currentCustomer = customer;
        populateCustomerInfo();
        this.currentLedgerPage = 1;
        loadCustomerSummary();
        loadCustomerLedger();
    }

    public void setOnBackAction(Runnable onBackAction) {
        this.onBackAction = onBackAction;
    }

    public void setOnEditAction(Runnable onEditAction) {
        this.onEditAction = onEditAction;
    }

    private void setupLedgerTable() {
        // Date
        colLedgerDate.setCellValueFactory(data -> new SimpleStringProperty(
                FormatterUtil.formatDateToDdMmYyyy(data.getValue().getTransactionDate())
        ));
        colLedgerDate.setStyle("-fx-alignment: CENTER;");

        // Type
        colLedgerType.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getTypeDisplay()));
        colLedgerType.setCellFactory(column -> new TableCell<CustomerLedgerEntry, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label badge = new Label(item);
                    badge.getStyleClass().add("badge-status");
                    if ("Hóa đơn".equalsIgnoreCase(item)) {
                        badge.setStyle("-fx-background-color: #EBF5FF; -fx-text-fill: #1E40AF; -fx-padding: 3 8; -fx-background-radius: 3; -fx-font-weight: bold;");
                    } else if ("Trả hàng".equalsIgnoreCase(item)) {
                        badge.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-padding: 3 8; -fx-background-radius: 3; -fx-font-weight: bold;");
                    } else if ("Thu nợ".equalsIgnoreCase(item)) {
                        badge.setStyle("-fx-background-color: #ECFDF5; -fx-text-fill: #065F46; -fx-padding: 3 8; -fx-background-radius: 3; -fx-font-weight: bold;");
                    } else {
                        badge.setStyle("-fx-background-color: #F3F4F6; -fx-text-fill: #374151; -fx-padding: 3 8; -fx-background-radius: 3;");
                    }
                    setGraphic(badge);
                    setText(null);
                    setStyle("-fx-alignment: CENTER;");
                }
            }
        });

        // Doc Code
        colLedgerDoc.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getDocCode()));
        colLedgerDoc.setStyle("-fx-alignment: CENTER-LEFT; -fx-font-weight: bold; -fx-text-fill: #2563EB;");

        // Debit: Tăng nợ (+)
        colLedgerDebit.setCellValueFactory(data -> {
            long val = data.getValue().getDebit();
            return new SimpleStringProperty(val > 0 ? String.format("%,d đ", val) : "-");
        });
        colLedgerDebit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold; -fx-text-fill: #111111;");

        // Credit: Giảm nợ (-)
        colLedgerCredit.setCellValueFactory(data -> {
            long val = data.getValue().getCredit();
            return new SimpleStringProperty(val > 0 ? String.format("%,d đ", val) : "-");
        });
        colLedgerCredit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold; -fx-text-fill: #047857;");

        // Balance: Dư nợ
        colLedgerBalance.setCellValueFactory(data -> {
            long val = data.getValue().getBalance();
            return new SimpleStringProperty(String.format("%,d đ", val));
        });
        colLedgerBalance.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold; -fx-text-fill: #DC2626;");

        // Note: Diễn giải
        colLedgerNote.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getNote()));
        colLedgerNote.setStyle("-fx-alignment: CENTER-LEFT; -fx-text-fill: #555555;");

        // Double Click mở chi tiết chứng từ
        ledgerTable.setRowFactory(tv -> {
            TableRow<CustomerLedgerEntry> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    CustomerLedgerEntry entry = row.getItem();
                    handleOpenLedgerDocDetail(entry);
                }
            });
            return row;
        });

        ledgerTable.setItems(ledgerList);
    }

    private void handleOpenLedgerDocDetail(CustomerLedgerEntry entry) {
        if (entry == null) return;
        if ("INVOICE".equalsIgnoreCase(entry.getType())) {
            try {
                Invoice invoice = invoiceDao.findById(entry.getDocId());
                if (invoice != null) {
                    openInvoiceDetailDialog(invoice);
                }
            } catch (SQLException e) {
                log.error("Lỗi tìm hóa đơn: {}", e.getMessage(), e);
            }
        } else if ("RETURN".equalsIgnoreCase(entry.getType())) {
            try {
                ReturnInvoice returnInvoice = returnInvoiceDao.findById(entry.getDocId());
                if (returnInvoice != null) {
                    openReturnDetailDialog(returnInvoice);
                }
            } catch (SQLException e) {
                log.error("Lỗi tìm phiếu trả hàng: {}", e.getMessage(), e);
            }
        } else if ("PAYMENT".equalsIgnoreCase(entry.getType())) {
            // Khi double click vào dòng Thu nợ, mở trực tiếp chi tiết của hóa đơn đó
            try {
                Invoice invoice = invoiceDao.findById(entry.getDocId());
                if (invoice != null) {
                    openInvoiceDetailDialog(invoice);
                }
            } catch (SQLException e) {
                log.error("Lỗi tìm hóa đơn tương ứng với khoản thu nợ: {}", e.getMessage(), e);
            }
        }
    }

    private void openReturnDetailDialog(ReturnInvoice returnInvoice) {
        if (returnInvoice == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/return-detail-dialog.fxml"));
            Parent root = loader.load();
            ReturnDetailController controller = loader.getController();
            controller.setReturnInvoice(returnInvoice);

            Stage stage = new Stage();
            stage.setTitle("Chi tiết phiếu trả hàng - " + returnInvoice.getCode());
            stage.initModality(Modality.APPLICATION_MODAL);
            if (ledgerTable.getScene() != null) {
                stage.initOwner(ledgerTable.getScene().getWindow());
            }
            stage.setScene(new Scene(root));
            stage.showAndWait();

            if (controller.isDataChanged()) {
                loadCustomerSummary();
                loadCustomerLedger();
            }
        } catch (IOException e) {
            log.error("Lỗi khi mở dialog chi tiết phiếu trả hàng: {}", e.getMessage(), e);
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Lỗi");
            alert.setHeaderText(null);
            alert.setContentText("Không thể mở chi tiết phiếu trả hàng: " + e.getMessage());
            alert.showAndWait();
        }
    }

    private void openInvoiceDetailDialog(Invoice invoice) {
        if (invoice == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/invoice-detail-dialog.fxml"));
            Parent root = loader.load();
            InvoiceDetailController controller = loader.getController();
            controller.setInvoice(invoice);

            Stage stage = new Stage();
            stage.setTitle("Chi tiết hóa đơn - " + invoice.getCode());
            stage.initModality(Modality.APPLICATION_MODAL);
            if (ledgerTable.getScene() != null) {
                stage.initOwner(ledgerTable.getScene().getWindow());
            }
            stage.setScene(new Scene(root));
            stage.showAndWait();

            // Nếu trong dialog chi tiết hóa đơn có phát sinh thu nợ hoặc thay đổi dữ liệu
            if (controller.isDataChanged()) {
                loadCustomerSummary();
                loadCustomerLedger();
            }
        } catch (Exception e) {
            log.error("Lỗi khi mở chi tiết hóa đơn: {}", e.getMessage(), e);
        }
    }

    private void populateCustomerInfo() {
        if (currentCustomer == null) return;
        
        lblCustomerName.setText(currentCustomer.getName());
        lblCode.setText(currentCustomer.getCode());
        lblPhone.setText(currentCustomer.getPhone());
        lblEmail.setText(currentCustomer.getEmail() != null ? currentCustomer.getEmail() : "-");
        if (currentCustomer.getDateOfBirth() != null) {
            lblDateOfBirth.setText(currentCustomer.getDateOfBirth().format(DATE_FORMATTER));
        } else {
            lblDateOfBirth.setText("-");
        }
        
        String genderStr = "-";
        if (currentCustomer.getGender() != null) {
            switch (currentCustomer.getGender()) {
                case MALE: genderStr = "Nam"; break;
                case FEMALE: genderStr = "Nữ"; break;
            }
        }
        lblGender.setText(genderStr);
        lblAddress.setText(currentCustomer.getAddress() != null ? currentCustomer.getAddress() : "-");
        lblNote.setText(currentCustomer.getNote() != null ? currentCustomer.getNote() : "-");
        boolean active = currentCustomer.isActive();
        lblStatus.setText(active ? "Hoạt động" : "Ngừng hoạt động");
        lblStatus.getStyleClass().removeAll("badge-status-active", "badge-status-inactive", "badge-status-danger");
        if (active) {
            lblStatus.getStyleClass().add("badge-status-active");
        } else {
            lblStatus.getStyleClass().add("badge-status-inactive");
        }
    }

    private void loadCustomerSummary() {
        if (currentCustomer == null) return;
        Task<CustomerLedgerSummary> task = new Task<CustomerLedgerSummary>() {
            @Override
            protected CustomerLedgerSummary call() throws Exception {
                return customerLedgerDao.getSummary(currentCustomer.getId());
            }
        };

        task.setOnSucceeded(e -> {
            CustomerLedgerSummary summary = task.getValue();
            if (summary != null) {
                lblTotalSales.setText(String.format("%,d đ", summary.getTotalSales()));
                lblTotalReturns.setText(String.format("%,d đ", summary.getTotalReturns()));
                lblTotalDebt.setText(String.format("%,d đ", summary.getNetDebt()));
            }
        });

        task.setOnFailed(e -> {
            log.error("Lỗi khi tải tổng hợp dòng tiền khách hàng", task.getException());
        });

        new Thread(task).start();
    }

    private void loadCustomerLedger() {
        if (currentCustomer == null) return;
        Task<PageResult<CustomerLedgerEntry>> loadTask = new Task<PageResult<CustomerLedgerEntry>>() {
            @Override
            protected PageResult<CustomerLedgerEntry> call() throws Exception {
                return customerLedgerDao.findPagedByCustomerId(currentCustomer.getId(), currentLedgerPage, LEDGER_PAGE_SIZE);
            }
        };

        loadTask.setOnSucceeded(e -> {
            PageResult<CustomerLedgerEntry> result = loadTask.getValue();
            ledgerList.setAll(result.getItems());
            ledgerPaginationControl.updateState(result.getPageIndex(), result.getPageSize(), result.getTotalItems());
        });

        loadTask.setOnFailed(e -> {
            log.error("Lỗi khi tải sổ nợ & dòng tiền: {}", e.getSource().getException().getMessage(), e.getSource().getException());
        });

        new Thread(loadTask).start();
    }

    @FXML
    private void handleBack() {
        if (onBackAction != null) onBackAction.run();
    }

    @FXML
    private void handleEdit() {
        if (onEditAction != null) onEditAction.run();
    }
}
