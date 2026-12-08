package com.eventqr.backend.service;

import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QrTokenServiceTest {
    private static final long NOW = 1_800_000_000L;
    private final TicketCodeGenerator gen = new TicketCodeGenerator();
    private final QrTokenService qr = new QrTokenService(6, 2, true,
            Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC));

    private Ticket ticket(boolean withSecret) {
        return Ticket.builder().ticketCode(gen.newTicketCode()).qrSecret(withSecret ? gen.newQrSecret() : null).build();
    }

    private void accept(String raw, Ticket t) {
        qr.verify(qr.parse(raw), t);
    }

    private void reject(String raw, Ticket t, ErrorCode expected) {
        assertThatThrownBy(() -> accept(raw, t)).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    void freshDynamicQrIsAccepted() {
        Ticket t = ticket(true);
        accept(QrTokenService.payload(t.getTicketCode(), t.getQrSecret(), NOW), t);
        accept(QrTokenService.payload(t.getTicketCode(), t.getQrSecret(), NOW - 6 * 30), t);   // mép quá khứ
        accept(QrTokenService.payload(t.getTicketCode(), t.getQrSecret(), NOW + 2 * 30), t);   // lệch đồng hồ
        assertThat(qr.parse(QrTokenService.payload(t.getTicketCode(), t.getQrSecret(), NOW)).ticketCode())
                .isEqualTo(t.getTicketCode());
    }

    @Test
    void screenshotsExpire() {
        Ticket t = ticket(true);
        reject(QrTokenService.payload(t.getTicketCode(), t.getQrSecret(), NOW - 7 * 30), t, ErrorCode.QR_EXPIRED);
        reject(QrTokenService.payload(t.getTicketCode(), t.getQrSecret(), NOW + 3 * 30), t, ErrorCode.QR_EXPIRED);
    }

    @Test
    void tamperedOrForeignQrIsInvalid() {
        Ticket t = ticket(true);
        String good = QrTokenService.payload(t.getTicketCode(), t.getQrSecret(), NOW);
        char last = good.charAt(good.length() - 1);
        reject(good.substring(0, good.length() - 1) + (last == 'A' ? 'B' : 'A'), t, ErrorCode.QR_INVALID);
        // Đổi window để kéo dài hạn → chữ ký không khớp
        String[] p = good.split("\\.");
        reject(p[0] + "." + p[1] + "." + (Long.parseLong(p[2]) + 1) + "." + p[3], t, ErrorCode.QR_INVALID);
        // Ký bằng secret khác (vé khác / secret đã xoay khi hủy)
        reject(QrTokenService.payload(t.getTicketCode(), gen.newQrSecret(), NOW), t, ErrorCode.QR_INVALID);
        // Vé chưa có secret không nhận QR động
        Ticket legacy = ticket(false);
        reject(QrTokenService.payload(legacy.getTicketCode(), gen.newQrSecret(), NOW), legacy, ErrorCode.QR_INVALID);
        for (String bad : new String[]{"EQR1.", "EQR1.a.b", "EQR1.code.notnum.sig", "EQR1.code.1.sig.extra", "EQR1..1.s",
                "EQR1.c.1.", "", "   "}) {
            reject(bad, t, ErrorCode.QR_INVALID);
        }
    }

    @Test
    void manualCodeOnlyForLegacyTickets() {
        Ticket upgraded = ticket(true);
        reject(upgraded.getTicketCode(), upgraded, ErrorCode.QR_INVALID);
        Ticket legacy = ticket(false);
        accept(legacy.getTicketCode().toLowerCase(), legacy);          // nhập tay, không phân biệt hoa/thường
        assertThat(qr.parse("  evt-2026-abcde ").ticketCode()).isEqualTo("EVT-2026-ABCDE");

        QrTokenService strict = new QrTokenService(6, 2, false, Clock.systemUTC());
        assertThatThrownBy(() -> strict.parse(legacy.getTicketCode())).isInstanceOf(AppException.class);
    }

    @Test
    void ticketCodesAre60BitCrockfordAndUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 100_000; i++) {
            String c = gen.newTicketCode();
            assertThat(c).matches("EVT-\\d{4}-[0-9A-HJKMNP-TV-Z]{4}-[0-9A-HJKMNP-TV-Z]{4}-[0-9A-HJKMNP-TV-Z]{4}");
            assertThat(seen.add(c)).as("trùng mã " + c).isTrue();
        }
        assertThat(gen.newQrSecret()).hasSize(43).doesNotContain("=").isNotEqualTo(gen.newQrSecret());
        assertThat("EVT-2026-ABCDE").matches(TicketCodeGenerator.LEGACY_CODE_REGEX);
        assertThat(gen.newTicketCode()).doesNotMatch(TicketCodeGenerator.LEGACY_CODE_REGEX);
    }

    /** Cùng véc-tơ với event_ticket_app/test/qr_payload_test.dart → app và server ký giống hệt nhau. */
    @Test
    void sharedVectorMatchesFlutter() {
        assertThat(QrTokenService.payload("EVT-2026-K7QM-4XRT-9BZD", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                1_800_000_000L)).isEqualTo("EQR1.EVT-2026-K7QM-4XRT-9BZD.60000000.4h09fMlQDeu6O3i7HKyB_A");
    }
}
