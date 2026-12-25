LRT Community Hub — 共享服务器低资源 Docker Compose 部署补丁
依据 deploy2.zip 及实际 Ubuntu 服务器检查数据调整。
现有服务器：2 vCPU，3.4 GiB RAM，检查时约 2 GiB available，25 GiB 可用磁盘。
原有运行容器 astrbot、docsvc、napcat 保留。Docker 和 Compose 已安装，无须重新安装。

本版改为在 Windows IntelliJ IDEA 本地编译，然后上传 JAR 和 Vue dist。
服务器只制作运行时镜像，不执行 Maven/npm 编译。不会修改原项目开发配置。
服务运行的初始内存限制：MySQL 640 MiB，后端 768 MiB，Nginx 96 MiB，总计 1504 MiB。
CPU 限额合计 1.30 vCPU；各容器日志轮转 10 MB × 3。
这些是隔离和初始资源预算，并不保证原有服务不受影响或程序在所有负载下稳定。
首次导入和拉取镜像仍消耗 CPU、内存、磁盘及带宽；需所有者同意并观察实际用量。
内存限制过低时容器可能 OOM，须评估服务器余量再调整，而非直接取消限制。

步骤 1：在现有 Ubuntu SSH 终端（只查询，不修改服务）：
sudo docker stats --no-stream
sudo docker system df
如果原有容器内存持续较高或服务器可用内存不足，先暂停部署。
确认 8080 空闲、没有同名 lrt-compose 项目后，继续步骤 2。
不要执行 docker system prune、docker stop 其他项目或重新安装 Docker。

步骤 2：将本补丁解压覆盖在原始完整项目根目录，与 system、deploy、project322.sql 同级。
Windows 本地 IDEA Terminal（不要在 SSH 远程终端执行）：
powershell -NoProfile -ExecutionPolicy Bypass -File .\deploy\docker\Upload.ps1 -FirstInstall

本地需要 JDK 21、Maven、Node.js 22 LTS（建议至少 22.12）及 Windows SSH/SCP/tar。
Maven 默认使用 PATH 或常见 IDEA 内置 Maven。若找不到：
IDEA Settings > Build Tools > Maven 查看 Maven home，再加参数：
-MavenPath "实际Maven目录\bin\mvn.cmd" -JavaHome "实际JDK21目录"
如本地构建失败，脚本停止，不上传旧产物；保留本地 IDE 正常开发方式。
脚本在临时目录测试并编译最新后端，使用服务器配置替换副本的 application.yml，
检查新密码策略类与容器配置，然后构建 Vue（API 相对路径 /api）。
不会上传原 application.yml、源码、node_modules、旧 jar、旧 dist 或本机密码库。
原有浏览器 Maps key 会按照 Vite 的编译方式进入公开前端资源，需正确限制来源。
首次提示 IMPORT：仅经授权才复制初始 SQL 和附件。随后可能要求多次输入 SSH 密码。
上传目标 ~/lrt-compose。若目录已经存在，停止并检查，不自动覆盖未知项目。

步骤 3：回到 Ubuntu SSH 终端：
cd ~/lrt-compose
sudo bash deploy/docker/prepare.sh
首次按提示输入 IMPORT 和当前有效的网易163 SMTP 授权码（不要把它写在命令参数中）。
脚本生成新的数据库密码，保存至受限 runtime/secrets。
原数据导入独立 MySQL 新卷 lrt-compose-mysql-data；不会导入宿主机已有数据库。
已有同名卷、项目或不完整初始化目录时停止，以免丢数据。
已公开过的 SSH 弱密码及 SMTP 授权码建议在上线前轮换。
原 SQL 包含历史数据及账号，正式上线前需确认授权、审查并修改默认账号密码。

步骤 4：启动（Ubuntu 终端，仍在 ~/lrt-compose）：
sudo docker compose config --quiet
sudo docker compose --parallel 1 up -d --build
sudo docker compose ps

前两条可逐条执行，确认没有报错再继续。首次镜像下载可能较慢。
Docker 不会在服务器编译项目源码，仅打包本地新产物；仍需获取 MySQL、JRE 和 Nginx 镜像。
若失败，查看实际日志：
sudo docker compose logs --tail=100 db backend web
sudo docker stats --no-stream
不要用 down -v 清理数据库；若需要只暂时停本项目：
sudo docker compose stop

步骤 5：Windows 本地另开 IDEA Terminal，用 SSH 转发验收页面：
ssh -p 22 -N -L 8080:127.0.0.1:8080 developer@8.134.212.9
保持窗口开启，浏览器访问 http://localhost:8080
若本机端口占用，先排查本机端口；无需修改其他服务器服务。
检查登录、网易邮箱重置密码、附件、地图、活动及管理界面。
只有真实邮箱成功收件才证明邮件发信链路通过。
这是私有验收，不是公网发布。后端9095和数据库3306不映射至宿主机。
正式部署时另行确认域名、HTTPS、备案及阿里云安全组，避免无加密的登录和密码流量。

以后更新：
本地 IDEA Terminal 执行相同 Upload.ps1，但去掉 -FirstInstall 参数。
Ubuntu SSH 终端先备份数据库及 runtime/state，再执行：
cd ~/lrt-compose
umask 077
sudo docker compose exec -T db sh -c 'MYSQL_PWD="$(cat /run/secrets/mysql-root-password)" mysqldump -uroot --single-transaction --no-tablespaces project322' > "$HOME/lrt-db-before-update-$(date +%Y%m%d-%H%M%S).sql"
sudo docker compose --parallel 1 up -d --build
sudo docker compose ps

更新保留初始 SQL、数据库卷、密钥和附件，上传旧版本构建产物与配置的备份目录。
这里不包含自动 schema migration 或完整自动回滚，数据库结构变化需先审核迁移。
定期管理本项目的旧版本备份和镜像占用；不使用全局清理命令。

验证范围：已核对源项目路径、密码策略、容器配置、Compose 资源上限、Bash 和模拟上传逻辑。
没有在用户的 Windows PowerShell 或真实服务器 Docker 环境执行端到端构建和启动。
启动前先检查宿主机现有容器占用；资源限制仍需实机验证。
