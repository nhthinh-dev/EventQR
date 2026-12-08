package com.eventqr.backend;

import com.eventqr.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 3.2d – khóa tài khoản và thu hồi phiên cùng commit hoặc cùng rollback. */
class LockRevocationAtomicityTest extends RegressionTestSupport {

    @SpyBean UserRepository userRepository;

    @Test
    void lockIsRolledBackWhenSessionRevocationFails() throws Exception {
        String admin = adminToken();
        String email = uniqueEmail("atomic");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "A", "email", email, "password", STRONG_PASSWORD))))
                .andExpect(status().isCreated());
        long id = userRepository.findByEmail(email).orElseThrow().getId();

        doThrow(new IllegalStateException("DB lỗi giữa chừng")).when(userRepository).bumpTokenVersion(anyLong());
        try {
            mvc.perform(auth(post("/api/admin/users/" + id + "/toggle-lock"), admin))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(userRepository);
        }
        assertThat(userRepository.findById(id).orElseThrow().getIsActive()).isTrue();
    }
}
