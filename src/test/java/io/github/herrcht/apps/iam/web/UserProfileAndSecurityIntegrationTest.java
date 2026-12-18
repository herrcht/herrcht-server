package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.shared.config.ServerProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserProfileAndSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ServerProperties serverProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanupSessions() {
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
    }

    @Test
    void shouldExposePlayerRoleFallbackAndEmptyPermissionsOnAuthMe() throws Exception {
        userRepository.saveAndFlush(User.builder()
                .nickname("ScoutOne")
                .email("scout@herrcht.io")
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nickname": "ScoutOne",
                                  "password": "Secret123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();

        String token = loginResult.getResponse().getHeader("X-Auth-Token");
        assertThat(token).isNotBlank();

        String[] expectedPermissions = new String[]{"ROLE_PLAYER"};
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("ScoutOne"))
                .andExpect(jsonPath("$.role").value("PLAYER"))
                .andExpect(jsonPath("$.permissions", containsInAnyOrder(expectedPermissions)));
    }

    @Test
    void shouldExposeAdminRoleAndAllPermissionsOnAuthMe() throws Exception {
        Role adminRole = roleRepository.findByCode("ADMIN").orElseThrow();

        userRepository.saveAndFlush(User.builder()
                .nickname("GrandAdmiral")
                .email("admiral@herrcht.io")
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .role(adminRole)
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nickname": "GrandAdmiral",
                                  "password": "Secret123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();

        String token = loginResult.getResponse().getHeader("X-Auth-Token");

        String[] expectedPermissions = java.util.Arrays.stream(Permission.values())
                .map(Enum::name)
                .filter(permission -> !permission.equals(Permission.ROLE_PLAYER.name()) && !permission.equals(Permission.ROLE_MODERATOR.name()))
                .toArray(String[]::new);

        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("GrandAdmiral"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.permissions", containsInAnyOrder(expectedPermissions)));
    }

    @Test
    void shouldExposeDefaultAdminFeatureFlagsInServerProperties() {
        assertThat(serverProperties.getAdmin()).isNotNull();
        assertThat(serverProperties.getAdmin().isUserRenameEnabled()).isTrue();
        assertThat(serverProperties.getAdmin().isUserPasswordResetEnabled()).isFalse();
        assertThat(serverProperties.getAdmin().isUserDeleteEnabled()).isFalse();
    }
}