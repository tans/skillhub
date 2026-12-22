# SkillHub → Multica（CLI）
 
在公开技能的已发布版本页，由 SkillHub 站点管理员选择工作区并导入。它复制指定版本，不修改 Multica 镜像，不自动覆盖同名技能，也不自动分配给 Agent。默认不启用。

## 配置在 SkillHub 后端进程所在环境

安装与目标 Multica 兼容的官方 `multica` CLI，用运行 SkillHub 后端的同一 OS 用户配置独立 profile（默认 `skillhub-import`）。容器部署时，二进制和受保护的 profile 必须在后端容器内可用；只在宿主机安装通常不够。使用专门的 Multica 身份，仅授权配置中的工作区。凭据存入该 profile，不进仓库、网页或命令参数。

- `SKILLHUB_MULTICA_CLI`：容器内的可执行文件绝对路径；留空即关闭。
- `SKILLHUB_MULTICA_PROFILE`：可选，默认 `skillhub-import`。
- `SKILLHUB_MULTICA_WORKSPACES`：允许选择的名称与 UUID，例如（示例 UUID 不是生产数据）：

  ```json
  [{"id":"10000000-0000-4000-8000-000000000001","name":"JAI"},
   {"id":"10000000-0000-4000-8000-000000000002","name":"Sandbox"}]
  ```

服务端沿用 SkillHub 的公共下载权限，并调用：

```sh
multica skill import --profile skillhub-import --workspace-id <UUID> --file <ZIP> --on-conflict fail
```

上传包上限 15 MiB；临时文件在命令结束后清理。命令超时或报错时先在 Multica 检查是否已有同名技能，不自动重试。首次配置完成后，请用测试工作区验证 CLI 可达性、权限与一次版本导入。CLI 的配置方式见 [Multica 官方文档](https://github.com/multica-ai/multica/blob/v0.16.1/apps/docs/content/docs/cli.mdx)。
