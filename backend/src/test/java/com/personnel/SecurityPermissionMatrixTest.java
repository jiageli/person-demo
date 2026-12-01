package com.personnel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personnel.security.UserPermissionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限矩阵回归：匿名 401、员工删除 403、经理跨部门 403、HR 200/201/204、
 * 重复工号 409、错误密码 401（统一文案）、改密与改角色审计。
 */
@SpringBootTest(properties = {
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.compatibility-verifier.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityPermissionMatrixTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserPermissionService permissionService;

    /**
     * 其他测试可能改过角色后回滚；清掉本地权限缓存，确保从种子 DB 重新加载。
     */
    @BeforeEach
    void resetPermissionCache() {
        for (long userId = 1; userId <= 4; userId++) {
            permissionService.evict(userId);
        }
    }

    @Test
    void anonymousIs401AndWrongPasswordIsUnified401() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        String ghost = "ghost-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        MvcResult ghostResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(ghost, "WrongPass1")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andReturn();

        MvcResult existingResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("hr01", "WrongPass1")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andReturn();

        String ghostMessage = json(ghostResult).get("message").asText();
        String existingMessage = json(existingResult).get("message").asText();
        assertThat(ghostMessage).isEqualTo("用户名或密码错误");
        assertThat(existingMessage).isEqualTo(ghostMessage);

        // 一次失败后仍可成功登录，并清空该 username+IP 的计数
        login("hr01", "Hr01@12345");
    }

    @Test
    void employeeDeleteIs403AndDataScopeIsSelfOnly() throws Exception {
        String token = login("emp01", "Emp01@12345");

        mockMvc.perform(delete("/api/employees/1").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/employees").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(1));

        mockMvc.perform(get("/api/employees/2").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void managerCrossDepartmentIs403() throws Exception {
        String token = login("mgr01", "Mgr01@12345");

        mockMvc.perform(get("/api/employees").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].departmentId").value(1))
                .andExpect(jsonPath("$.items[1].departmentId").value(1));

        mockMvc.perform(get("/api/employees/3").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        ObjectNode crossDept = employeeJson("M" + shortId(), "mgr-" + shortId() + "@example.com", 2);
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossDept)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(delete("/api/employees/1").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void hrCrudReturns200_201_204() throws Exception {
        String token = login("hr01", "Hr01@12345");

        mockMvc.perform(get("/api/employees").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5));

        String employeeNo = "S" + shortId();
        ObjectNode create = employeeJson(employeeNo, "sec-" + shortId() + "@example.com", 1);
        MvcResult created = mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.matchesPattern("/api/employees/\\d+")))
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();
        long id = json(created).get("id").asLong();

        ObjectNode update = employeeJson(employeeNo, "sec-" + shortId() + "@example.com", 1);
        update.put("version", 1);
        update.put("title", "安全回归岗位");
        mockMvc.perform(put("/api/employees/" + id)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.title").value("安全回归岗位"));

        mockMvc.perform(delete("/api/employees/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/employees/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void duplicateEmployeeNoAndEmailReturn409() throws Exception {
        String token = login("hr01", "Hr01@12345");

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                employeeJson("E001", "no-dup-" + shortId() + "@example.com", 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NO_DUPLICATED"));

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                employeeJson("S" + shortId(), "zhangwei@example.com", 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_DUPLICATED"));

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                employeeJson("S" + shortId(), "not-an-email", 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void passwordChangeIsAuditedAndAuditIsAdminOnly() throws Exception {
        String admin = login("admin", "Admin@12345");

        mockMvc.perform(put("/api/me/password")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"Admin@12345\",\"newPassword\":\"NewPass@12345\"}"))
                .andExpect(status().isOk());

        String rotated = login("admin", "NewPass@12345");
        mockMvc.perform(get("/api/me").header("Authorization", bearer(rotated)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", bearer(rotated))
                        .param("action", "CHANGE_PASSWORD")
                        .param("targetId", "1")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.items[0].action").value("CHANGE_PASSWORD"))
                .andExpect(jsonPath("$.items[0].targetType").value("USER"));

        String hr = login("hr01", "Hr01@12345");
        mockMvc.perform(get("/api/audit-logs").header("Authorization", bearer(hr)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(put("/api/users/4/roles")
                        .header("Authorization", bearer(hr))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCodes\":[\"EMPLOYEE\"]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(put("/api/users/4/roles")
                        .header("Authorization", bearer(rotated))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCodes\":[\"EMPLOYEE\"]}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", bearer(rotated))
                        .param("action", "UPDATE_ROLE")
                        .param("targetType", "USER")
                        .param("targetId", "4")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.items[0].action").value("UPDATE_ROLE"));
    }

    @Test
    void bcryptCostIsAtLeast10() {
        assertThat(passwordEncoder).isInstanceOf(BCryptPasswordEncoder.class);
        String hash = passwordEncoder.encode("Str0ngPass1");
        Matcher matcher = Pattern.compile("^\\$2[aby]\\$(\\d{2})\\$").matcher(hash);
        assertThat(matcher.find()).isTrue();
        assertThat(Integer.parseInt(matcher.group(1))).isGreaterThanOrEqualTo(10);
        assertThat(passwordEncoder.matches("Str0ngPass1", hash)).isTrue();
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(28800))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        String token = json(result).get("accessToken").asText();
        String payload = token.split("\\.")[1];
        JsonNode claims = objectMapper.readTree(Base64.getUrlDecoder().decode(payload));
        assertThat(claims.get("jti").asText()).isNotBlank();
        assertThat(claims.get("exp").asLong() - claims.get("iat").asLong()).isEqualTo(28800L);
        return token;
    }

    private String loginJson(String username, String password) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("username", username);
        node.put("password", password);
        return objectMapper.writeValueAsString(node);
    }

    private ObjectNode employeeJson(String employeeNo, String email, long departmentId) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("employeeNo", employeeNo);
        node.put("name", "权限矩阵员工");
        node.put("departmentId", departmentId);
        node.put("title", "安全测试");
        node.put("email", email);
        node.put("phone", "13900001111");
        node.put("hiredOn", "2025-01-15");
        return node;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String shortId() {
        return Long.toString(System.nanoTime() % 1_000_000L);
    }
}
