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
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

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

    @FXML private TabPane tabPaneCustomerHistory;

    // Tab 1: Sổ nợ & Dòng tiền (Customer Ledger)
    @FXML private TableView<CustomerLedgerEntry> ledgerTable;
    @FXML private Button btnPaymentHistory;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerDate;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerType;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerDoc;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerDebit;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerCredit;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerBalance;
    @FXML private TableColumn<CustomerLedgerEntry, String> colLedgerNote;
    @FXML private PaginationControl ledgerPaginationControl;
    private int currentLedgerPage = 1;
    private static final int LEDGER_PAGE_SIZE = 7;

    // Tab 2: Lịch sử trả hàng (Returns)
    @FXML private TextField txtFilterReturnCode;
    @FXML private TextField txtFilterReturnInvoiceCode;
    @FXML private DatePicker dpFilterReturnDate;
    @FXML private ComboBox<String> cbFilterReturnStatus;
    @FXML private TableView<ReturnInvoice> returnInvoiceTable;
    @FXML private TableColumn<ReturnInvoice, String> colReturnCode;
    @FXML private TableColumn<ReturnInvoice, String> colReturnInvoiceCode;
    @FXML private TableColumn<ReturnInvoice, String> colReturnDate;
    @FXML private TableColumn<ReturnInvoice, String> colReturnStatus;
    @FXML private PaginationControl returnPaginationControl;
    private int currentReturnPage = 1;
    private static final int RETURN_PAGE_SIZE = 7;

    private Customer currentCustomer;
    private CustomerLedgerDao customerLedgerDao;
    private ReturnInvoiceDao returnInvoiceDao;
    private InvoiceDao invoiceDao;

    private ObservableList<CustomerLedgerEntry> ledgerList;
    private ObservableList<ReturnInvoice> returnInvoiceList;
    private Runnable onBackAction;
    private Runnable onEditAction;

    @FXML
    public void initialize() {
        customerLedgerDao = new CustomerLedgerDao();
        returnInvoiceDao = new ReturnInvoiceDao();
        invoiceDao = new InvoiceDao();

        ledgerList = FXCollections.observableArrayList();
        returnInvoiceList = FXCollections.observableArrayList();
        
        setupLedgerTable();
        setupReturnTable();
        setupReturnFilters();

        ledgerPaginationControl.setPageSize(LEDGER_PAGE_SIZE);
        ledgerPaginationControl.setOnPageChangeListener(page -> {
            this.currentLedgerPage = page;
            loadCustomerLedger();
        });

        returnPaginationControl.setPageSize(RETURN_PAGE_SIZE);
        returnPaginationControl.setOnPageChangeListener(page -> {
            this.currentReturnPage = page;
            loadReturnInvoices();
        });
    }

    private void setupLedgerTable() {
        colLedgerDate.setCellValueFactory(data -> new SimpleStringProperty(
                FormatterUtil.formatDateToDdMmYyyy(data.getValue().getTransactionDate())
        ));
        colLedgerDoc.setCellValueFactory(new PropertyValueFactory<>("docCode"));
        colLedgerNote.setCellValueFactory(new PropertyValueFactory<>("note"));

        // Badge loại giao dịch
        colLedgerType.setCellValueFactory(new PropertyValueFactory<>("typeDisplay"));
        colLedgerType.setCellFactory(column -> new TableCell<CustomerLedgerEntry, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label lbl = new Label(item);
                    lbl.getStyleClass().add("badge-status");
                    if ("Hóa đơn".equalsIgnoreCase(item)) {
                        lbl.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #1D4ED8; -fx-padding: 3 8; -fx-background-radius: 4; -fx-font-weight: bold; -fx-font-size: 11px;");
                    } else if ("Trả hàng".equalsIgnoreCase(item)) {
                        lbl.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #D97706; -fx-padding: 3 8; -fx-background-radius: 4; -fx-font-weight: bold; -fx-font-size: 11px;");
                    } else { // Thu nợ
                        lbl.setStyle("-fx-background-color: #ECFDF5; -fx-text-fill: #047857; -fx-padding: 3 8; -fx-background-radius: 4; -fx-font-weight: bold; -fx-font-size: 11px;");
                    }
                    setGraphic(lbl);
                    setText(null);
                    setStyle("-fx-alignment: CENTER;");
                }
            }
        });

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
                log.error("Lỗi tìm phiếu trả: {}", e.getMessage(), e);
            }
        } else if ("PAYMENT".equalsIgnoreCase(entry.getType())) {
            try {
                Invoice invoice = invoiceDao.findById(entry.getDocId());
                if (invoice != null) {
                    openPaymentHistoryDialog(invoice);
                }
            } catch (SQLException e) {
                log.error("Lỗi tìm hóa đơn thanh toán: {}", e.getMessage(), e);
            }
        }
    }

    private void setupReturnTable() {
        colReturnCode.setCellValueFactory(new PropertyValueFactory<>("code"));
        colReturnInvoiceCode.setCellValueFactory(new PropertyValueFactory<>("invoiceCode"));
        colReturnDate.setCellValueFactory(data -> new SimpleStringProperty(
                FormatterUtil.formatDateToDdMmYyyy(data.getValue().getReturnDate())
        ));
        colReturnStatus.setCellValueFactory(data -> {
            String status = data.getValue().getStatus();
            String displayStatus = status;
            if ("COMPLETED".equalsIgnoreCase(status) || "Hoàn tất".equalsIgnoreCase(status)) {
                displayStatus = "Hoàn tất";
            } else if ("CANCELED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status) || "Đã hủy".equalsIgnoreCase(status)) {
                displayStatus = "Đã hủy";
            }
            return new SimpleStringProperty(displayStatus);
        });

        colReturnStatus.setCellFactory(column -> new TableCell<ReturnInvoice, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label lbl = new Label(item);
                    lbl.getStyleClass().add("badge-status");
                    if ("Hoàn tất".equals(item)) {
                        lbl.getStyleClass().add("badge-status-active");
                    } else {
                        lbl.getStyleClass().add("badge-status-danger");
                    }
                    setGraphic(lbl);
                    setText(null);
                    setStyle("-fx-alignment: CENTER;");
                }
            }
        });

        returnInvoiceTable.setRowFactory(tv -> {
            TableRow<ReturnInvoice> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    ReturnInvoice rowData = row.getItem();
                    openReturnDetailDialog(rowData);
                }
            });
            return row;
        });

        returnInvoiceTable.setItems(returnInvoiceList);
    }

    private void setupReturnFilters() {
        setupDatePicker(dpFilterReturnDate);
        cbFilterReturnStatus.setItems(FXCollections.observableArrayList(
                "Tất cả", "Hoàn tất", "Đã hủy"
        ));
        cbFilterReturnStatus.setValue("Tất cả");

        txtFilterReturnCode.textProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
        txtFilterReturnInvoiceCode.textProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
        dpFilterReturnDate.valueProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
        cbFilterReturnStatus.valueProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
    }

    private void setupDatePicker(DatePicker datePicker) {
        datePicker.setConverter(new StringConverter<LocalDate>() {
            @Override
            public String toString(LocalDate date) {
                return date != null ? DATE_FORMATTER.format(date) : "";
            }
            @Override
            public LocalDate fromString(String string) {
                if (string == null || string.trim().isEmpty()) return null;
                try {
                    return LocalDate.parse(string.trim(), DATE_FORMATTER);
                } catch (Exception e) {
                    return null;
                }
            }
        });
    }

    @FXML
    private void handleClearReturnDate() {
        dpFilterReturnDate.setValue(null);
    }
    
    public void initData(Customer customer, Runnable onBack, Runnable onEdit) {
        this.currentCustomer = customer;
        this.onBackAction = onBack;
        this.onEditAction = onEdit;
        
        populateCustomerInfo();
        loadCustomerSummary();
        loadCustomerLedger();
        loadReturnInvoices();
    }

    private void openReturnDetailDialog(ReturnInvoice returnInvoice) {
        if (returnInvoice == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/return-detail-dialog.fxml"));
            Parent root = loader.load();

            ReturnDetailController controller = loader.getController();
            controller.setReturnInvoice(returnInvoice);

            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            if (returnInvoiceTable != null && returnInvoiceTable.getScene() != null) {
                stage.initOwner(returnInvoiceTable.getScene().getWindow());
            }
            stage.setTitle("Chi tiết Phiếu Trả Hàng - " + returnInvoice.getCode());

            javafx.geometry.Rectangle2D screenBounds = javafx.stage.Screen.getPrimary().getVisualBounds();
            double popupWidth = screenBounds.getWidth() * 0.8;
            double popupHeight = Math.min(screenBounds.getHeight() * 0.85, 750);

            Scene scene = new Scene(root, popupWidth, popupHeight);
            if (getClass().getResource("/css/app.css") != null) {
                scene.getStylesheets().add(getClass().getResource("/css/app.css").toExternalForm());
            }
            stage.setScene(scene);
            stage.showAndWait();

            if (controller.isDataChanged()) {
                loadCustomerSummary();
                loadCustomerLedger();
                loadReturnInvoices();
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

    @FXML
    private void handleOpenPaymentHistory() {
        CustomerLedgerEntry selected = ledgerTable.getSelectionModel().getSelectedItem();
        Invoice targetInvoice = null;
        if (selected != null) {
            try {
                targetInvoice = invoiceDao.findById(selected.getDocId());
            } catch (SQLException ignored) {}
        }
        
        // Nếu không chọn dòng cụ thể, lấy hóa đơn còn nợ gần nhất của khách
        if (targetInvoice == null) {
            try {
                List<Invoice> customerInvoices = invoiceDao.findByCustomerId(currentCustomer.getId());
                for (Invoice inv : customerInvoices) {
                    if (inv.getDebt() > 0) {
                        targetInvoice = inv;
                        break;
                    }
                }
                if (targetInvoice == null && !customerInvoices.isEmpty()) {
                    targetInvoice = customerInvoices.get(0);
                }
            } catch (SQLException ignored) {}
        }

        if (targetInvoice != null) {
            openPaymentHistoryDialog(targetInvoice);
        } else {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Thông báo");
            alert.setHeaderText(null);
            alert.setContentText("Khách hàng này hiện chưa có hóa đơn nào để thanh toán nợ.");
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
        } catch (Exception e) {
            log.error("Lỗi khi mở chi tiết hóa đơn: {}", e.getMessage(), e);
        }
    }

    private void openPaymentHistoryDialog(Invoice invoice) {
        if (invoice == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/invoice-payment-history-dialog.fxml"));
            Parent root = loader.load();
            InvoicePaymentHistoryController controller = loader.getController();
            controller.setInvoice(invoice);

            Stage stage = new Stage();
            stage.setTitle("Lịch sử thanh toán & Thu nợ - " + invoice.getCode());
            stage.initModality(Modality.APPLICATION_MODAL);
            if (ledgerTable.getScene() != null) {
                stage.initOwner(ledgerTable.getScene().getWindow());
            }
            stage.setScene(new Scene(root));
            stage.showAndWait();

            if (controller.isPaymentRecorded()) {
                loadCustomerSummary();
                loadCustomerLedger();
            }
        } catch (Exception e) {
            log.error("Lỗi khi mở lịch sử thanh toán: {}", e.getMessage(), e);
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

    private void loadReturnInvoices() {
        if (currentCustomer == null) return;
        String filterReturnCode = txtFilterReturnCode != null ? txtFilterReturnCode.getText() : null;
        String filterInvoiceCode = txtFilterReturnInvoiceCode != null ? txtFilterReturnInvoiceCode.getText() : null;
        String filterDate = null;
        if (dpFilterReturnDate != null && dpFilterReturnDate.getValue() != null) {
            filterDate = dpFilterReturnDate.getValue().format(DateTimeFormatter.ISO_LOCAL_DATE);
        }
        String filterStatus = cbFilterReturnStatus != null ? cbFilterReturnStatus.getValue() : null;

        final String finalReturnCode = filterReturnCode;
        final String finalInvoiceCode = filterInvoiceCode;
        final String finalDate = filterDate;
        final String finalStatus = filterStatus;

        Task<PageResult<ReturnInvoice>> loadTask = new Task<PageResult<ReturnInvoice>>() {
            @Override
            protected PageResult<ReturnInvoice> call() throws Exception {
                return returnInvoiceDao.findPagedByCustomerId(
                        currentCustomer.getId(), finalReturnCode, finalInvoiceCode, finalDate, finalStatus, currentReturnPage, RETURN_PAGE_SIZE
                );
            }
        };

        loadTask.setOnSucceeded(e -> {
            PageResult<ReturnInvoice> result = loadTask.getValue();
            returnInvoiceList.setAll(result.getItems());
            returnPaginationControl.updateState(result.getPageIndex(), result.getPageSize(), result.getTotalItems());
        });

        loadTask.setOnFailed(e -> {
            log.error("Lỗi khi tải danh sách phiếu trả hàng: {}", e.getSource().getException().getMessage(), e.getSource().getException());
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
