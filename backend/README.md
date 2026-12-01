# personnel-service

人员管理系统后端（Java 8 + Spring Boot 2.7.18 + Spring Security 5.7 + MyBatis-Plus 3.5.5 + Flyway）。

## 构建与测试

```bash
cd backend
mvn -B -q verify            # 单元/集成测试 + 打包
mvn -B -q -DskipTests package
```

## 本地/测试启动

```bash
# zero-dependency test profile: H2(MySQL mode) + in-process blacklist/rate-limit
java -jar backend/target/personnel-service.jar \
  --spring.profiles.active=test --server.port=18080 \
  --spring.cloud.nacos.config.enabled=false

curl -s http://127.0.0.1:18080/actuator/health
```

初始账号：`admin/Admin@12345`、`hr01/Hr01@12345`、`mgr01/Mgr01@12345`、`emp01/Emp01@12345`（仅演示，生产必须改密）。

## 接口

- `POST /api/auth/login`、`POST /api/auth/logout`
- `GET /api/me`、`PUT /api/me/password`、`GET /api/departments`
- `GET/POST /api/employees`、`GET/PUT/DELETE /api/employees/{id}`
- `GET /api/employees/export`、`POST /api/employees/{id}/restore`
- `GET /api/audit-logs`（ADMIN）、`PUT /api/users/{id}/roles`（ADMIN）
- `GET /actuator/health`

错误体固定 `{code,message,requestId}`，响应头 `X-Request-Id`。

## 配置

- `bootstrap.yml`：Nacos `server-addr=${NACOS_ADDR:127.0.0.1:8848}`、`namespace=${NACOS_NAMESPACE:public}`、`group=DEFAULT_GROUP`、`file-extension=yaml`、`shared-configs=common.yaml`
- `application-test.yml`：H2 + 进程内组件，关闭 Nacos/Redis 健康检查
- `application-local.yml`：本地兜底，关闭 Nacos
- 生产：MySQL 8 + Redis 7；密钥只来自环境变量/Nacos

## 数据库迁移

- MySQL 8：`src/main/resources/db/migration/V1__init.sql`、`V2__seed.sql`
- H2（test）：`src/main/resources/db/migration-h2/` 同构 SQL

## 安全

- JWT HS256 8 小时，claims 仅 uid/jti/exp；登出写 Redis 黑名单，Redis 故障时降级进程内黑名单
- `@PreAuthorize` 方法级权限；数据范围用 `LambdaQueryWrapper` 追加条件
- 登录失败同 username+IP 5 次锁定 15 分钟，第 6 次 429
- 审计 AOP 写 `audit_log`，只追加；覆盖 CREATE/UPDATE/DELETE/RESTORE/EXPORT/UPDATE_ROLE/CHANGE_PASSWORD
- 日志消息与异常堆栈统一脱敏邮箱、手机号；登录失败统一 401，不区分账号是否存在
