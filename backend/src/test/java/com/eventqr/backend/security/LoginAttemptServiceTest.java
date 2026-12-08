package com.eventqr.backend.security;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Phase 3 – đặt chỗ nguyên tử trước BCrypt; đăng nhập đúng chỉ hoàn lại đúng suất của chính nó. */
class LoginAttemptServiceTest {

    @Test
    void fiveFailuresPerAccountAndIp() {
        LoginAttemptService s = new LoginAttemptService();
        for (int i = 0; i < 5; i++) {
            s.onFailure(s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow());
        }
        assertThat(s.tryAcquire("a@x.vn", "1.1.1.1")).isEmpty();
        assertThat(s.tryAcquire("a@x.vn", "2.2.2.2")).isPresent();      // IP khác không bị ảnh hưởng
        assertThat(s.tryAcquire("b@x.vn", "1.1.1.1")).isPresent();      // email khác cùng IP vẫn thử được
    }

    @Test
    void thirtyFailuresPerIpAcrossAccounts() {
        LoginAttemptService s = new LoginAttemptService();
        for (int i = 0; i < LoginAttemptService.MAX_PER_IP; i++) {
            s.onFailure(s.tryAcquire("u" + i + "@x.vn", "9.9.9.9").orElseThrow());
        }
        assertThat(s.tryAcquire("moi@x.vn", "9.9.9.9")).isEmpty();
    }

    @Test
    void successInBetweenDoesNotFreeSlotsOfPendingAttempts() {
        LoginAttemptService s = new LoginAttemptService();
        List<LoginAttemptService.Reservation> pending = new ArrayList<>();
        for (int i = 0; i < 4; i++) pending.add(s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow());   // 4 đang chạy BCrypt
        LoginAttemptService.Reservation ok = s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow();
        s.onSuccess(ok);                                                   // lần đúng xen giữa
        // 4 suất đang chạy vẫn chiếm chỗ: chỉ thêm được đúng 1 (thay cho suất vừa hoàn lại)
        s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow();
        assertThat(s.tryAcquire("a@x.vn", "1.1.1.1")).isEmpty();
        pending.forEach(s::onFailure);
        assertThat(s.tryAcquire("a@x.vn", "1.1.1.1")).isEmpty();          // vẫn bị chặn: đã là 5 lần sai
    }

    @Test
    void successRemovesOnlyItsOwnSlotFromIpQueueAndClearsFinishedFailures() {
        LoginAttemptService s = new LoginAttemptService();
        LoginAttemptService.Reservation other = s.tryAcquire("b@x.vn", "1.1.1.1").orElseThrow();   // suất của request khác
        for (int i = 0; i < 3; i++) s.onFailure(s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow());
        LoginAttemptService.Reservation mine = s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow();
        s.onSuccess(mine);
        // Lần sai đã xong của a@ được xóa → a@ lại có đủ 5 suất
        for (int i = 0; i < 5; i++) s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow();
        assertThat(s.tryAcquire("a@x.vn", "1.1.1.1")).isEmpty();
        // Suất của b@ vẫn còn trong hàng đợi IP (không bị pollLast nhầm)
        s.onFailure(other);
        for (int i = 0; i < 4; i++) s.onFailure(s.tryAcquire("b@x.vn", "1.1.1.1").orElseThrow());
        assertThat(s.tryAcquire("b@x.vn", "1.1.1.1")).isEmpty();
    }

    @Test
    void cleanupDropsEmptyQueues() {
        LoginAttemptService s = new LoginAttemptService();
        s.onSuccess(s.tryAcquire("a@x.vn", "1.1.1.1").orElseThrow());
        s.cleanup();
        assertThat(s.trackedKeys()).isZero();
    }
}
