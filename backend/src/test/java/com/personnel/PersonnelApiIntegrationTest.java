package com.personnel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.compatibility-verifier.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PersonnelApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void healthIsPublicAndAnonymousEmployeesReturns401() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void loginFailureIsGenericAndSixthAttemptIsRateLimited() throws Exception {
        MvcResult wrong = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"WrongPass1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("用户名或密码错误"))
                .andReturn();
        assertThat(wrong.getResponse().getHeader("X-Request-Id")).isNotBlank();

        String ghost = "ghost-" + UUID.randomUUID();
        for (int i = 1; i <= 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson(ghost, "BadPass1")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("用户名或密码错误"));
        }
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(ghost, "BadPass1")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        login("admin", "Admin@12345");
    }

    @Test
    void logoutBlacklistsTokenAndIsIdempotent() throws Exception {
        String token = login("hr01", "Hr01@12345");
        mockMvc.perform(get("/api/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("hr01"))
                .andExpect(jsonPath("$.roles[0]").value("HR"));

        mockMvc.perform(post("/api/auth/logout").header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/logout").header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
    }

    @Test
    void hrCrudUniquenessOptimisticLockRestoreExportAndAudit() throws Exception {
        String hrToken = login("hr01", "Hr01@12345");
        String adminToken = login("admin", "Admin@12345");

        ObjectNode create = employeeJson("T900", "t900@example.com", 1, "测试岗位");
        MvcResult created = mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.matchesPattern("/api/employees/\\d+")))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(1))
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/employees/" + id).header("Authorization", bearer(hrToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeNo").value("T900"))
                .andExpect(jsonPath("$.departmentName").value("技术部"));

        ObjectNode stale = employeeJson("T900", "t900@example.com", 1, "旧版本冲突");
        stale.put("version", 999);
        mockMvc.perform(put("/api/employees/" + id)
                        .header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(stale)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        ObjectNode noVersion = employeeJson("T900", "t900@example.com", 1, "无版本更新");
        mockMvc.perform(put("/api/employees/" + id)
                        .header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(noVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("无版本更新"))
                .andExpect(jsonPath("$.version").value(2));

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                employeeJson("E001", "dup-no@example.com", 1, "重复工号"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NO_DUPLICATED"));

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                employeeJson("T901", "zhangwei@example.com", 1, "重复邮箱"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_DUPLICATED"));

        ObjectNode badEmail = employeeJson("T902", "not-an-email", 1, "非法邮箱");
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badEmail)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        ObjectNode badDept = employeeJson("T903", "t903@example.com", 999, "未知部门");
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badDept)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(get("/api/employees/999999").header("Authorization", bearer(hrToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(delete("/api/employees/" + id).header("Authorization", bearer(hrToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/employees/" + id).header("Authorization", bearer(hrToken)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/employees/" + id + "/restore")
                        .header("Authorization", bearer(hrToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/employees/" + id + "/restore")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.deletedAt").value(org.hamcrest.Matchers.nullValue()));

        mockMvc.perform(post("/api/employees/" + id + "/restore")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_DELETED"));

        JsonNode list = json(mockMvc.perform(get("/api/employees")
                        .header("Authorization", bearer(hrToken))
                        .param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.total").isNumber())
                .andReturn());
        long total = list.get("total").asLong();

        MvcResult exported = mockMvc.perform(get("/api/employees/export")
                        .header("Authorization", bearer(hrToken)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();
        byte[] csv = exported.getResponse().getContentAsByteArray();
        assertThat(csv[0] & 0xFF).isEqualTo(0xEF);
        assertThat(csv[1] & 0xFF).isEqualTo(0xBB);
        assertThat(csv[2] & 0xFF).isEqualTo(0xBF);
        String csvText = new String(csv, StandardCharsets.UTF_8).substring(1);
        String[] lines = csvText.split("\n");
        assertThat(lines[0]).isEqualTo("employeeNo,name,department,title,email,phone,hiredOn,status");
        assertThat(lines.length - 1).isEqualTo(total);

        JsonNode audit = json(mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", bearer(adminToken))
                        .param("targetId", String.valueOf(id))
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn());
        List<String> actions = new ArrayList<>();
        audit.get("items").forEach(node -> actions.add(node.get("action").asText()));
        assertThat(actions).contains("CREATE", "UPDATE", "DELETE", "RESTORE");

        JsonNode exportAudit = json(mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", bearer(adminToken))
                        .param("action", "EXPORT")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(exportAudit.get("total").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(exportAudit.get("items").get(0).get("action").asText()).isEqualTo("EXPORT");
    }

    @Test
    void roleDataScopeMatrix() throws Exception {
        String empToken = login("emp01", "Emp01@12345");
        mockMvc.perform(get("/api/employees").header("Authorization", bearer(empToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(1));
        mockMvc.perform(get("/api/employees/2").header("Authorization", bearer(empToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(delete("/api/employees/1").header("Authorization", bearer(empToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(empToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                employeeJson("T910", "t910@example.com", 1, "越权新增"))))
                .andExpect(status().isForbidden());

        String mgrToken = login("mgr01", "Mgr01@12345");
        mockMvc.perform(get("/api/employees").header("Authorization", bearer(mgrToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].departmentId").value(1))
                .andExpect(jsonPath("$.items[1].departmentId").value(1));
        mockMvc.perform(get("/api/employees/3").header("Authorization", bearer(mgrToken)))
                .andExpect(status().isForbidden());
        ObjectNode crossDept = employeeJson("E003", "wangqiang@example.com", 2, "跨部门编辑");
        mockMvc.perform(put("/api/employees/3")
                        .header("Authorization", bearer(mgrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossDept)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", bearer(mgrToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                employeeJson("T911", "t911@example.com", 2, "跨部门新增"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/employees/1").header("Authorization", bearer(mgrToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/audit-logs").header("Authorization", bearer(mgrToken)))
                .andExpect(status().isForbidden());

        String adminToken = login("admin", "Admin@12345");
        mockMvc.perform(get("/api/audit-logs").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());

        mockMvc.perform(put("/api/users/4/roles")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCodes\":[\"EMPLOYEE\",\"MANAGER\"]}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/employees").header("Authorization", bearer(empToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        JsonNode roleAudit = json(mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", bearer(adminToken))
                        .param("action", "UPDATE_ROLE")
                        .param("targetType", "USER")
                        .param("targetId", "4")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(roleAudit.get("total").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(roleAudit.get("items").get(0).get("targetType").asText()).isEqualTo("USER");
    }

    @Test
    void changePasswordValidationAndSuccess() throws Exception {
        String token = login("admin", "Admin@12345");

        mockMvc.perform(put("/api/me/password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(put("/api/me/password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(put("/api/me/password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"WrongOld1\",\"newPassword\":\"NewPass@12345\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OLD_PASSWORD_MISMATCH"));

        mockMvc.perform(put("/api/me/password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"Admin@12345\",\"newPassword\":\"NewPass@12345\"}"))
                .andExpect(status().isOk());

        String newToken = login("admin", "NewPass@12345");
        mockMvc.perform(get("/api/me").header("Authorization", bearer(newToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false))
                .andExpect(jsonPath("$.permissions").isArray());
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
        return json(result).get("accessToken").asText();
    }

    private String loginJson(String username, String password) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("username", username);
        node.put("password", password);
        return objectMapper.writeValueAsString(node);
    }

    private ObjectNode employeeJson(String employeeNo, String email, long departmentId, String title) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("employeeNo", employeeNo);
        node.put("name", "测试员工");
        node.put("departmentId", departmentId);
        node.put("title", title);
        node.put("email", email);
        node.put("phone", "13800009999");
        node.put("hiredOn", "2024-06-01");
        return node;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
