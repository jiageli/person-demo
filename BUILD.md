# 构建与运行说明

本交付 zip 不包含 `backend/target/personnel-service.jar`：它是约 61 MB 的 Spring Boot fat jar，超过平台单产物 20 MiB 上限。请从下面的源码重建；本次交付环境里的现成 jar 仍保留在运行工作区 `backend/target/personnel-service.jar`，可直接取用。

## 后端

```bash
cd backend
mvn -B -q package
# 本地/test profile 运行（H2 + 进程内 Redis/限流，零外部依赖）
java -jar target/personnel-service.jar \
  --spring.profiles.active=test --server.port=18080 \
  --spring.cloud.nacos.config.enabled=false
```

生产 profile 需要 MySQL 8、Redis 7、Nacos 2.2.3；按 `deploy/nacos/` 和 `deploy/.env.example` 配置环境变量，不要把密码/JWT 密钥写入仓库。

## 前端

```bash
cd frontend
npm ci
npm run build
# dist/ 由 deploy/nginx.conf 托管，/api 反代到后端
```

## 测试

```bash
cd backend && mvn -B -q verify
cd frontend && npm ci && npm run build && npm run test -- --run
bash scripts/looptest.sh   # 需要先构建 jar；会启动 test profile 并跑完整矩阵
```

## 说明

- 初始账号：`admin / Admin@12345`（首登改密）。
- 本 zip 含源码、`frontend/dist/`、`deploy/`、`scripts/`、`docs/` 以及 `requirement.md`、`design.md`、`backend-report.md`、`ui-report.md`、`security-report.md`、`ops-report.md`、`test-report.md`、`review.md`。
- `delivery.md` 由交付汇总节点在打包后单独生成，不在本 zip 内。
- 不要把 `backend/target/` 的中间产物或 `frontend/node_modules/` 提交到仓库。
