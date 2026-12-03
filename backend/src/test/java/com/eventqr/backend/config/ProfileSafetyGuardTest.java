package com.eventqr.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Phase 0 – prod không được trộn với profile nới lỏng (dev/test). */
class ProfileSafetyGuardTest {

    private static void run(String... profiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        new ProfileSafetyGuard().postProcessEnvironment(env, new SpringApplication());
    }

    @Test
    void prodCombinedWithRelaxedProfileIsRejected() {
        assertThatThrownBy(() -> run("prod", "dev")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> run("dev", "prod")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> run("test", "prod")).isInstanceOf(IllegalStateException.class);
        // Windows + classpath dạng thư mục: "DEV" vẫn nạp application-dev.properties
        assertThatThrownBy(() -> run("PROD", "DEV")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> run("prod", " Dev ")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void nonCanonicalProfileNamesAreRejected() {
        // "PROD" trong JAR không nạp application-prod.properties → không được chạy âm thầm với cấu hình gốc
        assertThatThrownBy(() -> run("PROD")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> run("Prod")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> run(" prod")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> run("Dev")).isInstanceOf(IllegalStateException.class);
        MockEnvironment env = new MockEnvironment();
        env.setDefaultProfiles("PROD");
        assertThatThrownBy(() -> new ProfileSafetyGuard().postProcessEnvironment(env, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void conflictingDefaultProfilesAreRejectedWhenNoneActive() {
        MockEnvironment env = new MockEnvironment();
        env.setDefaultProfiles("dev", "prod");
        assertThatThrownBy(() -> new ProfileSafetyGuard().postProcessEnvironment(env, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class);

        MockEnvironment explicit = new MockEnvironment();
        explicit.setDefaultProfiles("dev", "prod");
        explicit.setActiveProfiles("prod");   // active ghi đè default → chỉ prod được nạp
        assertThatNoException().isThrownBy(
                () -> new ProfileSafetyGuard().postProcessEnvironment(explicit, new SpringApplication()));
    }

    @Test
    void singleProfilesAreAllowed() {
        assertThatNoException().isThrownBy(() -> run("prod"));
        assertThatNoException().isThrownBy(() -> run("dev"));
        assertThatNoException().isThrownBy(() -> run("test"));
        assertThatNoException().isThrownBy(() -> run());
    }
}
