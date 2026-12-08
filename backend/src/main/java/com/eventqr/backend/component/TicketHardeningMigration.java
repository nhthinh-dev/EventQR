package com.eventqr.backend.component;

import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.enums.TicketStatus;
import com.eventqr.backend.repository.TicketRepository;
import com.eventqr.backend.service.TicketCodeGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Chạy MỘT lần (Phụ lục B.3): {@code --app.migration.harden-tickets=true --app.qr.issue-secrets=true}, rồi tắt.
 * Cấp qr_secret cho vé cũ và thay mã vé kiểu cũ (~20 bit, đoán được) của vé CHƯA dùng. Vé đã check-in giữ nguyên
 * mã (lịch sử). Chạy lại vô hại: vé đã có secret / mã mới thì bỏ qua.
 */
@Component
@ConditionalOnProperty(name = "app.migration.harden-tickets", havingValue = "true")
@Slf4j
public class TicketHardeningMigration implements CommandLineRunner {
    private final TicketRepository ticketRepository;
    private final TicketCodeGenerator gen;
    private final TransactionTemplate tx;
    private final boolean issueSecrets;

    public TicketHardeningMigration(TicketRepository ticketRepository, TicketCodeGenerator gen, TransactionTemplate tx,
                                    @Value("${app.qr.issue-secrets:false}") boolean issueSecrets) {
        this.ticketRepository = ticketRepository;
        this.gen = gen;
        this.tx = tx;
        this.issueSecrets = issueSecrets;
    }

    @Override
    public void run(String... args) {
        if (!issueSecrets) {   // cấp secret cho vé cũ = bắt buộc QR động → chỉ khi app mới đã tới tay người dùng
            throw new IllegalStateException(
                    "Bật app.qr.issue-secrets=true (sau khi phát hành app QR động) trước khi chạy migration.");
        }
        Integer n = tx.execute(status -> migrate());
        log.info("TicketHardeningMigration: cập nhật {} vé", n);
    }

    int migrate() {
        int n = 0;
        for (Ticket t : ticketRepository.findAll()) {
            boolean changed = false;
            if (t.getQrSecret() == null) {
                t.setQrSecret(gen.newQrSecret());
                changed = true;
            }
            if (t.getStatus() == TicketStatus.VALID && t.getTicketCode().matches(TicketCodeGenerator.LEGACY_CODE_REGEX)) {
                String c;
                do {
                    c = gen.newTicketCode();
                } while (ticketRepository.existsByTicketCode(c));
                t.setTicketCode(c);
                changed = true;
            }
            if (changed) n++;
        }
        return n;
    }
}
