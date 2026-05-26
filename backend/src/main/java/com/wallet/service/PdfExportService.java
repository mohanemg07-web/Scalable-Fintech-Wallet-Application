package com.wallet.service;

import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Div;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.wallet.exception.ApiException;
import com.wallet.model.Account;
import com.wallet.model.LedgerEntry;
import com.wallet.model.Transaction;
import com.wallet.model.User;
import com.wallet.repository.AccountRepository;
import com.wallet.repository.LedgerEntryRepository;
import com.wallet.repository.TransactionRepository;
import com.wallet.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Generates printable PDF receipts using iText 7.
 *
 * Authorization is enforced at the service boundary: only a user who is the sender or
 * receiver of a transaction may generate its receipt.
 */
@Service
public class PdfExportService {

    private static final DeviceRgb BRAND = new DeviceRgb(17, 17, 17);
    private static final DeviceRgb MUTED = new DeviceRgb(110, 110, 110);
    private static final DeviceRgb LINE = new DeviceRgb(230, 230, 230);
    private static final DeviceRgb WARN_BG = new DeviceRgb(254, 249, 195);
    private static final DeviceRgb WARN_FG = new DeviceRgb(146, 64, 14);

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public PdfExportService(TransactionRepository transactionRepository,
                            AccountRepository accountRepository,
                            UserRepository userRepository,
                            LedgerEntryRepository ledgerEntryRepository) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    public byte[] generateForUser(UUID transactionId, UUID requestingUserId) {
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ApiException("TRANSACTION_NOT_FOUND", "Transaction not found", HttpStatus.NOT_FOUND));
        Account sender = accountRepository.findById(tx.getSenderId())
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Sender account missing", HttpStatus.NOT_FOUND));
        Account receiver = accountRepository.findById(tx.getReceiverId())
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Receiver account missing", HttpStatus.NOT_FOUND));
        if (!sender.getUserId().equals(requestingUserId) && !receiver.getUserId().equals(requestingUserId)) {
            throw new ApiException("FORBIDDEN", "Cannot export this transaction", HttpStatus.FORBIDDEN);
        }
        return generateTransactionReceipt(tx, sender, receiver);
    }

    public byte[] generateTransactionReceipt(Transaction tx, Account sender, Account receiver) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (PdfWriter writer = new PdfWriter(baos);
             PdfDocument pdf = new PdfDocument(writer);
             Document doc = new Document(pdf, PageSize.A4)) {

            doc.setMargins(36, 36, 36, 36);

            // Header bar
            Div header = new Div()
                    .setBackgroundColor(BRAND)
                    .setPadding(16)
                    .setMarginBottom(20);
            header.add(new Paragraph("Fintech Wallet")
                    .setFontColor(ColorConstants.WHITE)
                    .setFontSize(18)
                    .setBold()
                    .setMargin(0));
            header.add(new Paragraph("Transaction receipt")
                    .setFontColor(new DeviceRgb(220, 220, 220))
                    .setFontSize(11)
                    .setMargin(0));
            doc.add(header);

            // Top: amount headline
            doc.add(new Paragraph(String.format("%.4f %s", tx.getAmount(), tx.getCurrency()))
                    .setFontSize(28)
                    .setBold()
                    .setMarginBottom(2));
            doc.add(new Paragraph("Status: " + tx.getStatus().name())
                    .setFontColor(MUTED)
                    .setMarginBottom(18));

            doc.add(divider());

            // Identity table
            User senderUser = userRepository.findById(sender.getUserId()).orElse(null);
            User receiverUser = userRepository.findById(receiver.getUserId()).orElse(null);
            Table info = new Table(UnitValue.createPercentArray(new float[]{1, 2}))
                    .useAllAvailableWidth().setMarginTop(12).setMarginBottom(12);
            info.addCell(label("Transaction ID")).addCell(value(tx.getId().toString()));
            info.addCell(label("Date")).addCell(value(tx.getCreatedAt() != null ? tx.getCreatedAt().toString() : "—"));
            info.addCell(label("Sender")).addCell(value(senderUser != null ? senderUser.getEmail() : sender.getId().toString()));
            info.addCell(label("Receiver")).addCell(value(receiverUser != null ? receiverUser.getEmail() : receiver.getId().toString()));
            info.addCell(label("Amount")).addCell(value(String.format("%.4f %s", tx.getAmount(), tx.getCurrency())));
            if (tx.getDescription() != null && !tx.getDescription().isBlank()) {
                info.addCell(label("Description")).addCell(value(tx.getDescription()));
            }
            doc.add(info);

            // Fraud warning if flagged
            if ("FLAGGED".equals(tx.getStatus().name())) {
                Div warn = new Div()
                        .setBackgroundColor(WARN_BG)
                        .setBorder(new SolidBorder(new DeviceRgb(250, 204, 21), 1))
                        .setPadding(12).setMarginTop(8).setMarginBottom(12);
                warn.add(new Paragraph("Flagged for review").setBold().setFontColor(WARN_FG).setMargin(0));
                if (tx.getFraudScore() != null) {
                    warn.add(new Paragraph(String.format("Risk score: %.2f", tx.getFraudScore()))
                            .setFontColor(WARN_FG).setMargin(0));
                }
                if (tx.getFraudReason() != null) {
                    warn.add(new Paragraph(tx.getFraudReason()).setFontColor(WARN_FG).setMargin(0));
                }
                doc.add(warn);
            }

            doc.add(divider());

            // Ledger entries
            doc.add(new Paragraph("Ledger entries").setBold().setMarginTop(10).setMarginBottom(6));
            List<LedgerEntry> entries = ledgerEntryRepository.findByTransactionId(tx.getId());
            Table ledger = new Table(UnitValue.createPercentArray(new float[]{1, 3, 1.5f, 1.5f}))
                    .useAllAvailableWidth();
            ledger.addHeaderCell(header("Direction"));
            ledger.addHeaderCell(header("Account"));
            ledger.addHeaderCell(header("Amount"));
            ledger.addHeaderCell(header("Balance after"));
            for (LedgerEntry e : entries) {
                ledger.addCell(value(e.getDirection().name()));
                ledger.addCell(value(e.getAccountId().toString()));
                ledger.addCell(value(String.format("%.4f", e.getAmount())));
                ledger.addCell(value(String.format("%.4f", e.getBalanceAfter())));
            }
            doc.add(ledger);

            // Footer
            doc.add(new Paragraph("Generated " + Instant.now())
                    .setFontColor(MUTED).setFontSize(9)
                    .setTextAlignment(TextAlignment.RIGHT)
                    .setMarginTop(24));
        } catch (Exception e) {
            throw new ApiException("PDF_FAILED", "Could not generate PDF: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
        return baos.toByteArray();
    }

    private Cell label(String text) {
        return new Cell()
                .add(new Paragraph(text).setFontColor(MUTED).setFontSize(10).setMargin(0))
                .setBorder(com.itextpdf.layout.borders.Border.NO_BORDER)
                .setPaddingBottom(4);
    }

    private Cell value(String text) {
        return new Cell()
                .add(new Paragraph(text == null ? "—" : text).setFontSize(11).setMargin(0))
                .setBorder(com.itextpdf.layout.borders.Border.NO_BORDER)
                .setPaddingBottom(4);
    }

    private Cell header(String text) {
        return new Cell()
                .add(new Paragraph(text).setBold().setFontSize(10).setMargin(0))
                .setBorder(com.itextpdf.layout.borders.Border.NO_BORDER)
                .setBorderBottom(new SolidBorder(LINE, 1))
                .setPaddingBottom(6);
    }

    private Div divider() {
        return new Div()
                .setBorderTop(new SolidBorder(LINE, 1))
                .setHeight(1)
                .setMarginTop(8).setMarginBottom(8);
    }
}
