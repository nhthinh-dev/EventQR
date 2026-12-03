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
    }

    @Test
    void singleProfilesAreAllowed() {
        assertThatNoException().isThrownBy(() -> run("prod"));
        assertThatNoException().isThrownBy(() -> run("dev"));
        assertThatNoException().isThrownBy(() -> run("test"));
        assertThatNoException().isThrownBy(() -> run());
    }
}
