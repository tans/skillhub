# Jai SkillHub 二次开发清单

这份文件是 `tans/skillhub` 相对官方 `iflytek/skillhub` 的**权威且唯一二次开发清单**。`AGENTS.md` 要求每项 SkillHub 工作先读本清单。不要在其他文档另建平行清单；其他文档应链接到这里。2026-12-07 的[同步 PR #5](https://github.com/tans/skillhub/pull/5) 已将官方 [`faee21d`](https://github.com/iflytek/skillhub/commit/faee21dc5cd91eafddf2865305362b4dcb6125c6) 合入下游 [`d5a78cbf`](https://github.com/tans/skillhub/commit/d5a78cbfba2a45ccc93d542261a73ad36f73d2b1)。清单中的实现状态以源码为准，发布和生产验收以 `deploy/minapp/production.json` 及生产目录 `deployment.json` 为准。

## 2026-12-17 同步核对

本次比对从 `faee21d` 到 [官方 ae7f97c22](https://github.com/iflytek/skillhub/commit/ae7f97c22)。以下各项继续保留。候选源码中 Eval 控制器、HMAC 回调、扫描门禁、两项重复迁移和评估标签均在，官方新增企业身份功能仍需保留 Jai 管理入口和本地密码权限检查。普通市场搜索保留空间选择及管理员查询未索引技能的逻辑，官方任务搜索单独使用原有可见性检查。已核对游客发布路由、global / PUBLIC 提示与内置技能永久删除审计查询。中英文指南继续用 skicli，内置指南和模板逐字相同。Minapp 沿用原有持久卷与镜像覆盖方式，Web 镜像同步当前 Nginx 脱敏规则和运行时配置脚本。以上为源码和构建核对，未覆盖真实账号操作或外部自动化投递。

官方 `3a6e07582` 重排了已在本站执行的 V140–V142。仅针对旧校验和 `549298328 / 216629334 / -416161022` 的库，在备份和隔离恢复验证后停写，单事务补执行新 V140 除已有索引外的语句及完整新 V142，核实旧 V141 与旧 V142 拼接逐字等于新 V141，再同步这三行 Flyway 脚本名、描述和校验和。原始历史随备份保存。其他环境先核对历史，禁止直接跳过校验。仓库保留官方 SQL 原文。

## 2026-12-22 DEV 同步核对

本次切换到 `origin/DEV` 的 `33177f803`，该分支在当前 `main` (`7fa3137d`) 之上合入 PR #7 和 PR #8。已逐项复查本清单中的 Eval、用户与空间管理、市场空间筛选、游客发布、内置技能删除、skicli 指南、Jai 登录和 Minapp 部署实现。DEV 的新增实现是 Multica 技能导入接口和个人 API token 恢复，未替换现有管理入口、权限边界、空间筛选、游客发布约定、登录方式、skicli 文案或部署覆盖。`R__jai_0003_api_token_recovery.sql` 仅增加 Jai repeatable migration，服务端发布前须在备份和隔离数据库验证后执行。令牌恢复仍由当前会话用户授权，默认 token 只在账号激活或显式开关回填时创建，源码核对了加密存储、owner 范围和已有 token 保留规则。2026-12-22 生产已运行 DEV Web 与服务端源码 `83e9be68`，容器健康、双域名首页/搜索/指南/OIDC 跳转通过，重复迁移成功。令牌恢复密钥独立置于生产私有 `.jai.env` 并另行 root-only 备份，批量回填关闭；生产 Multica CLI 尚未配置，导入接口保持不可用。Web 新交互、登录态 token 恢复及 Multica 导入未做真实账号端到端操作。

2026-12-23 同步官方 `iflytek/skillhub` 到 `25f9532a`。官方新增 CLI verify、GitHub 同步可信发布、组织登录策略与 setup link，并带来 V156–V159。已保留 Jai 的 Eval 扫描完成事件、现有管理入口、空间筛选、游客发布、skicli 默认客户端和 Token/Multica 扩展，同时合并官方的 GitHub 扫描完成 hook、企业登录策略和新 Web 路由。已在隔离备份验证并在生产执行 V156–V159，生产数据库当前为 V159，备份位于 `backups/dev-sync-7edab948-20261223T122735Z`。官方大范围 Web 与服务端变化已合入 DEV，Web 和服务端均已完成构建与公网验收。

部署验收脚本已随个人发布指南更新，将 Web 验收锚点从旧的游客 helper 文案改为页面实际调用的个人 token 创建接口。该调整保留了公网指南、空间筛选和发布路由检查，避免官方同步后因已移除的旧文案误判发布失败。

## 官方尚无同等实现，独立维护

| 功能 | 当前实现和需要保留的行为 | 同步时怎么核对 |
| --- | --- | --- |
| Skill Eval 与上传静态评测 | 上传版本保留 TRACE 文档检查并经现有扫描门禁投递 Multica webhook。Multica 自动建任务，专用 Agent 使用签名接口读取事件指定版本的 SKILL.md，公开页面按原有技能可见性展示结果，回传摘要、优点和改进建议。已发布版本的静态结果按技能原有可见性展示；维护者可查看既有用例、成对报告和内部运行详情。原有管理员与 CLI 授权保留。详见 [Eval 与自动化协议](docs/skicli-eval-v1.md) 和 JAI-115。 | 保留版本隔离、现有评测数据、技能可见性、签名回调、扫描门禁及 webhook 幂等投递。Multica 自动化 `85dc9709-5a24-40fa-b11d-780c408b6ee3` 复用 trigger `2985c8df-bb8c-42b6-9549-e4d125340caa`。若官方引入同类能力，核对权限、报告协议及历史数据兼容后重估。 |

## 官方已有相关能力，每次同步重估差异

| 功能 | 官方基础与下游差异 | 当前决策与替换条件 |
| --- | --- | --- |
| 用户与空间管理后台 | 复用官方管理接口和角色模型。下游提供 `/admin` 统一入口，整合用户管理、空间创建和成员管理，用户管理员和超级管理员可在用户管理中直接设置现有本地账号的新密码，超级管理员账号由同级管理员管理。详见[管理后台说明](deploy/minapp/ADMIN.md)和[实现提交](https://github.com/tans/skillhub/commit/f24ba6cc)。 | 保留入口和现有管理操作。官方后台具备同等入口、操作和权限边界时，优先回归官方页面。 |
| 市场按空间筛选与系统管理员全站查看 | 官方搜索支持命名空间参数，下游给登录用户增加「已加入空间」下拉，选项来自 `GET /api/web/me/namespaces`，所选空间仍走现有搜索参数。未登录时不展示此下拉。系统管理员按现有平台角色查看全部空间和技能，含私有及未编入市场索引的技能。空间成员和写权限仍按实际归属计算。实现位于 `web/src/pages/search.tsx`、`web/src/features/search/market-search-controls.tsx`，回归用例在 `web/src/pages/search.test.tsx`。详见[实现提交](https://github.com/tans/skillhub/commit/de27ff50)。 | 保留。上游同步和 Web 发布均核对登录状态下的空间选项、筛选、保留其他条件及清除行为。官方筛选能覆盖这些行为时，复用官方控件。 |
| 登录用户技能发布引导 | `/publish-guide` 仅登录后展示，直接使用当前账号可恢复且具备 `skill:submit` 权限的默认 Token 生成完整提示词，一键复制；不再展示游客发布提示词。详见 [PR #11](https://github.com/tans/skillhub/pull/11)。 | 保留登录后直接复制与退出或切换账号清空旧凭证的行为；不得恢复游客提示词。既有发布 API 按权限继续独立核对，不在本条删除。 |
| 已永久删除的内置技能不再导入 | 官方支持内置技能初始化及永久删除。下游初始化用 PostgreSQL JSONB 包含查询精确匹配永久删除审计记录中的空间 ID 和 slug，跳过曾删除的内置技能。详见[原实现提交](https://github.com/tans/skillhub/commit/cd96d8f5)。 | 保留。若官方提供等效的持久标记或跳过机制，先核对已删除技能的历史兼容，再删除下游判断。 |

## 明确分岔的产品与部署路线

| 路线 | 下游约定 | 同步时怎么核对 |
| --- | --- | --- |
| `skicli` 是默认客户端，官网 Agent 指南随之适配 | 官方使用仓库内的 `skillhub` CLI。Jai 默认安装独立维护的 [`tans/skicli`](https://github.com/tans/skicli)，面向 `skillhub.minapp.xin`，保留 `SKICLI_*` 环境变量。已发布的 `skicli@0.2.0` 使用 `~/.skicli/` 保存用户状态，技能目录仍使用 `.skillcli/metadata.json`。匿名 `/registry/skill.md` 由 `web/src/docs/skill.md.template` 构建生成；内置 `skillhub-cli` Skill 的 `SKILL.md` 与该模板保持一致，版本为 2.0.3。`Dockerfile.web` 必须同步复制模板，因为基础镜像启动脚本会从该模板生成公开指南；发布验收逐字比较公网响应与本次构建指南。中英文快速开始、CLI 指南和 FAQ 使用 `skicli` 命令。详见[下游交付说明](docs/skicli-downstream-rollout.md)和 [PR #1](https://github.com/tans/skillhub/pull/1)。 | 保留默认客户端和现有 REST、包格式及 ClawHub 兼容。上游指南、内置 Skill 或 CLI 文档变更时，逐项对照客户端名称、npm 包、默认地址、环境变量、用户状态路径、安装元数据路径和实际命令，再决定保留或采用上游内容。确认镜像同时包含构建指南与模板，且公网响应匹配构建文件；核对实际发布版本与打包产物后更新所有副本和本条记录。 |
| Jai 统一登录 | 2026-12-17 接入 Authentik。两个生产域名共用官方 Spring OIDC 客户端 `jai`，按当前域名回调。2026-12-28 用户决定普通 Web 登录只提供 OneAuth：当后端广告 OneAuth 时，导航登录直接走授权入口，普通 /login 及 /register 只显示 OneAuth；未配置 OneAuth 的部署及明确组织邀请、恢复和企业策略流程保持原行为。本地密码、JAI 的底层身份、账号合并及管理员恢复能力不删除。已有账号通过 `/settings/accounts` 双方确认合并，不按同名、邮箱自动关联。 OneAuth 经独立入口验证邮箱签名断言，使用独立供应商标识和同一准入、账号状态与会话流程。| 保留。核对 `AuthMethodCatalog`、`CustomOidcUserService` 和账号合并策略，验证两个域名只显示一个普通入口且直接跳转 OneAuth、保留 returnTo、失败回退不循环，并核对未启用 OneAuth 的部署和明确组织流程仍可用；不得恢复普通页面的密码/JAI 多入口。重新部署 server 时必须使用生产 `compose.server.yml` 加载私有 `.jai.env`。勿在仓库保存凭据。 核对 [OneAuth 部署配置](deploy/minapp/README.md#oneauth-邮箱登录)、两域名回调、Redis 一次性状态及代理日志脱敏。 |
| Minapp 独立部署 | `deploy/minapp` 维护站点专用 Compose 覆盖、备份与回退、Web 镜像覆盖，以及与旧后端搭配时的站点展示配置。详见[部署手册](deploy/minapp/README.md)和[管理后台发布说明](deploy/minapp/ADMIN.md)。 | 保留站点部署约定。旧后端兼容开关随实际部署版本重估，确认接口可用后可移除。源码同步、镜像发布和数据库升级分别核验。 |

## 迁移、发布与研究

- **Flyway 迁移编号。** 官方 `V` 编号与 SQL 原样保留。Jai 的幂等迁移放在 `db/jai-migration/`，使用 `R__jai_<顺序>_<说明>.sql`，由 Flyway 在版本迁移之后执行。Eval 使用 `R__jai_0001_skill_eval.sql` 和 `R__jai_0002_skill_eval_automation.sql`。2026-12-07 已只读核对生产库的 V129 历史，并在隔离实例恢复真实备份、升级到 V142。已执行过旧 Eval V130 的环境须单独核对历史及数据，并先在隔离环境验证。详见[同步说明](deploy/minapp/upstream-sync-20261205.md)。
- **Eval CLI 上传（服务端与客户端源码已合并）。** [SkillHub #6](https://github.com/tans/skillhub/pull/6) 提供摘要上传接口和授权，[skicli #6](https://github.com/tans/skicli/pull/6) 提供下载用例与上传结果的命令。对外发布时按[跨仓库发布检查](docs/skicli-downstream-rollout.md#cross-repository-release-checks)核对实际部署版本、npm 包和权限。
- **Skills over MCP（研究）。** 已有[整合研究](docs/skills-over-mcp.md)，当前盘点未发现下游服务实现。实现后再按届时的官方支持情况登记。

## 每次与官方同步时的维护流程

1. 记录准备同步的官方提交 SHA，对照上次盘点基线复查整份清单。结合官方源码、发布说明和实际行为核对是否新增了同等能力，同时检查下游新增的差异有没有漏记。
2. 对有重叠的条目比较用户可见行为、权限、数据、API 和客户端兼容性。选择**回归官方**、**保留下游**或**采用官方实现并保留必要扩展**，在条目中更新决定、理由和验证依据。若改变已经明确分岔的产品路线，记录决定并联动更新相关契约与文档。
3. 合并前在候选源码中逐项确认需保留的能力。用适用的检查覆盖入口、权限、迁移或客户端行为，并记录待验证项。由官方替代的条目在等效行为及数据兼容得到确认后移出活跃清单，替换依据保留在提交或对应 Issue、PR 中。
4. 在同一次改动中更新本文件的比对基线、条目状态和证据。新建或修改二开时同样更新对应条目，至少注明维护类别、需要保留的行为、源码或决策链接和下次重估条件。
5. 合并后检查最终源码仍实现每项“保留”行为，再构建并核对部署产物；生产部署记录只代表已发布 SHA，不能代替源码清单或合并审查。
