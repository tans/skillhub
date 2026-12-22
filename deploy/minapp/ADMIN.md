# 管理后台发布与使用

管理员登录后，从头像菜单进入「管理后台」，或打开 `/admin`。

- 用户管理 `/admin/users`：搜索、状态筛选、分页、账号审批与启停、平台角色调整、发起密码重置（依赖邮件配置）。
- 空间管理 `/admin/namespaces`：创建空间、搜索与筛选、成员添加/移除和角色调整、所有权转移、冻结/解冻、归档/恢复。
- 用户管理员可管理用户；空间管理仅超级管理员可用。页面权限与原后端鉴权同时生效，未改变现有角色模型。

本次复用 v0.2.26 的管理接口，仅替换 web；server、scanner、数据库与持久卷保持原版本。源码 DEV 与生产应用版本不同，不能因此顺带更新后端镜像或数据库迁移。

## 自动迭代发布

SkillHub Web 使用唯一的本机生产标签 `skillhub-minapp-web:production`。Web 代码合并并推送到 `DEV` 后，在源码仓库 `/data/skillhub-code` 执行：

```bash
bash scripts/deploy-minapp-web.sh
```

脚本快进同步 `origin/DEV`，按项目锁定的 pnpm 版本构建 Web，更新 `/data/skillhub/.env.release` 中的镜像引用，仅重建 web 容器，等待健康检查，并核对两个公开首页及搜索 API。验收通过后，源码 `production.json` 和生产 `deployment.json` 会记录部署源码 SHA、镜像 ID 和验收时间，脚本提交并推送源码记录，再删除旧的 `skillhub-minapp-web` 镜像标签，只留下 `production`。清理范围不包含其他项目镜像。

当前生产后端要求 Web 构建将 `VITE_SITE_PRESENTATION_ENABLED` 设为 `false`。Dockerfile 复用生产 Nginx 基础镜像和配置，只覆盖静态文件。生产 Compose 固定组合 `compose.release.yml`、`compose.host.yml`、`compose.server.yml` 和 `compose.web.yml`，通过 `--no-deps web` 发布。后端、扫描器、数据库和数据卷不由此流程升级。后端或数据库迁移须独立核对兼容性、迁移和恢复流程。

发布只保留一个生产镜像标签，不保留可直接切换的旧镜像副本。发布前应确认提交适配当前生产 API。构建、容器健康或公网验收失败时脚本停止，不会删除旧镜像标签；恢复指定旧版需要从源码重新构建。

部署状态提交在 `production.json`，生产目录的 `deployment.json` 保存线上运行副本。`.env.release` 含私密配置，不入库。
