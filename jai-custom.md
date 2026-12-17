# Jai SkillHub 二次开发清单

这份文件是 `tans/skillhub` 相对官方 `iflytek/skillhub` 的**权威且唯一二次开发清单**。`AGENTS.md` 要求每项 SkillHub 工作先读本清单。不要在其他文档另建平行清单；其他文档应链接到这里。2026-12-07 的[同步 PR #5](https://github.com/tans/skillhub/pull/5) 已将官方 [`faee21d`](https://github.com/iflytek/skillhub/commit/faee21dc5cd91eafddf2865305362b4dcb6125c6) 合入下游 [`d5a78cbf`](https://github.com/tans/skillhub/commit/d5a78cbfba2a45ccc93d542261a73ad36f73d2b1)。清单中的实现状态以源码为准，发布和生产验收以 `deploy/minapp/production.json` 及生产目录 `deployment.json` 为准。

## 2026-12-17 同步核对

本次比对从 `faee21d` 到 [官方 ae7f97c22](https://github.com/iflytek/skillhub/commit/ae7f97c22)。以下各项继续保留。候选源码中 Eval 控制器、HMAC 回调、扫描门禁、两项重复迁移和评估标签均在，官方新增企业身份功能仍需保留 Jai 管理入口和本地密码权限检查。普通市场搜索保留空间选择及管理员查询未索引技能的逻辑，官方任务搜索单独使用原有可见性检查。已核对游客发布路由、global / PUBLIC 提示与内置技能永久删除审计查询。中英文指南继续用 skicli，内置指南和模板逐字相同。Minapp 沿用原有持久卷与镜像覆盖方式，Web 镜像同步当前 Nginx 脱敏规则和运行时配置脚本。以上为源码和构建核对，未覆盖真实账号操作或外部自动化投递。

官方 `3a6e07582` 重排了已在本站执行的 V140–V142。仅针对旧校验和 `549298328 / 216629334 / -416161022` 的库，在备份和隔离恢复验证后停写，单事务补执行新 V140 除已有索引外的语句及完整新 V142，核实旧 V141 与旧 V142 拼接逐字等于新 V141，再同步这三行 Flyway 脚本名、描述和校验和。原始历史随备份保存。其他环境先核对历史，禁止直接跳过校验。仓库保留官方 SQL 原文。

## 官方尚无同等实现，独立维护

| 功能 | 当前实现和需要保留的行为 | 同步时怎么核对 |
| --- | --- | --- |
| 私有 Skill Eval 工作区与上传自动评测 | 维护者按技能版本维护评测用例，在本地完成有技能和无技能的配对评测，再导入汇总并查看通过率差。上传版本静态检查 `SKILL.md` 的文档信号，生成 TRACE 五维结果，不执行包内容；扫描通过后由 hook 通知 Multica 自动化，创建可见的人工评测审核任务。评估页展示五维雷达图、分项检查和说明，并保留通用 Skill/Harness 报告展示。技能详情「评估」标签对所有访客可见。平台 `SUPER_ADMIN`、`SKILL_ADMIN`、`USER_ADMIN` 可跨空间读取与下载已发布技能，并使用 `skill:read` token 读取版本 Eval 和提交报告；定义用例仍需浏览器管理员/维护者权限，自动运行结果回调仍校验 HMAC。详见 [Eval V1 与自动化协议](docs/skicli-eval-v1.md)。 | 保留版本隔离、维护者读写权限、管理员评测读取/回传、扫描门禁和既有评测数据。静态维度分数只反映文档信号命中，不是运行质量或发布认证。Multica 自动化 `85dc9709-5a24-40fa-b11d-780c408b6ee3` 使用 webhook trigger `2985c8df-bb8c-42b6-9549-e4d125340caa`；上线前需在 SkillHub 私有环境配置对应 URL 和回调签名密钥，并部署后端迁移。验证 webhook 签名、幂等投递、回调校验、权限和迁移。若官方引入同类工作区，核对权限、报告协议和数据迁移后重估。 |

## 官方已有相关能力，每次同步重估差异

| 功能 | 官方基础与下游差异 | 当前决策与替换条件 |
| --- | --- | --- |
| 用户与空间管理后台 | 复用官方管理接口和角色模型。下游提供 `/admin` 统一入口，整合用户管理、空间创建和成员管理，用户管理员和超级管理员可在用户管理中直接设置现有本地账号的新密码，超级管理员账号由同级管理员管理。详见[管理后台说明](deploy/minapp/ADMIN.md)和[实现提交](https://github.com/tans/skillhub/commit/f24ba6cc)。 | 保留入口和现有管理操作。官方后台具备同等入口、操作和权限边界时，优先回归官方页面。 |
| 市场按空间筛选与系统管理员全站查看 | 官方搜索支持命名空间参数，下游给登录用户增加「已加入空间」下拉，选项来自 `GET /api/web/me/namespaces`，所选空间仍走现有搜索参数。未登录时不展示此下拉。系统管理员按现有平台角色查看全部空间和技能，含私有及未编入市场索引的技能。空间成员和写权限仍按实际归属计算。实现位于 `web/src/pages/search.tsx`、`web/src/features/search/market-search-controls.tsx`，回归用例在 `web/src/pages/search.test.tsx`。详见[实现提交](https://github.com/tans/skillhub/commit/de27ff50)。 | 保留。上游同步和 Web 发布均核对登录状态下的空间选项、筛选、保留其他条件及清除行为。官方筛选能覆盖这些行为时，复用官方控件。 |
| 游客技能发布引导 | 公共 `/publish-guide` 页面介绍 skicli、`@global/skillhub-publish` 和人工审核，提供不含凭证的可复制提示词。游客助手固定要求 `global` / `PUBLIC`，并说明扫描和审核状态。 | 保留账号发布与游客代提交两条路径的边界；不要把 helper 凭证放进页面、提示词或 analytics。核对游客流程默认 `global`，且结果说明待审不等于发布。 |
| 已永久删除的内置技能不再导入 | 官方支持内置技能初始化及永久删除。下游初始化用 PostgreSQL JSONB 包含查询精确匹配永久删除审计记录中的空间 ID 和 slug，跳过曾删除的内置技能。详见[原实现提交](https://github.com/tans/skillhub/commit/cd96d8f5)。 | 保留。若官方提供等效的持久标记或跳过机制，先核对已删除技能的历史兼容，再删除下游判断。 |

## 明确分岔的产品与部署路线

| 路线 | 下游约定 | 同步时怎么核对 |
| --- | --- | --- |
| `skicli` 是默认客户端，官网 Agent 指南随之适配 | 官方使用仓库内的 `skillhub` CLI。Jai 默认安装独立维护的 [`tans/skicli`](https://github.com/tans/skicli)，面向 `skillhub.minapp.xin`，保留 `SKICLI_*` 环境变量。已发布的 `skicli@0.2.0` 使用 `~/.skicli/` 保存用户状态，技能目录仍使用 `.skillcli/metadata.json`。匿名 `/registry/skill.md` 由 `web/src/docs/skill.md.template` 构建生成；内置 `skillhub-cli` Skill 的 `SKILL.md` 与该模板保持一致，版本为 2.0.3。`Dockerfile.web` 必须同步复制模板，因为基础镜像启动脚本会从该模板生成公开指南；发布验收逐字比较公网响应与本次构建指南。中英文快速开始、CLI 指南和 FAQ 使用 `skicli` 命令。详见[下游交付说明](docs/skicli-downstream-rollout.md)和 [PR #1](https://github.com/tans/skillhub/pull/1)。 | 保留默认客户端和现有 REST、包格式及 ClawHub 兼容。上游指南、内置 Skill 或 CLI 文档变更时，逐项对照客户端名称、npm 包、默认地址、环境变量、用户状态路径、安装元数据路径和实际命令，再决定保留或采用上游内容。确认镜像同时包含构建指南与模板，且公网响应匹配构建文件；核对实际发布版本与打包产物后更新所有副本和本条记录。 |
| Jai 统一登录 | 2026-12-17 接入 Authentik。两个生产域名共用官方 Spring OIDC 客户端 `jai`，按当前域名回调，保留本地密码登录。已有账号通过 `/settings/accounts` 双方确认合并，不按同名、邮箱自动关联。 | 保留。核对 `AuthMethodCatalog`、`CustomOidcUserService` 和账号合并策略，验证两个域名的授权跳转及原登录。重新部署 server 时必须使用生产 `compose.server.yml` 加载私有 `.jai.env`。勿在仓库保存凭据。 |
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
