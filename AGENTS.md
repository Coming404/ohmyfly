# AGENTS.md

# 沟通与界面

-   结论前置，主动语态，紧密相关的细节放在一起；使用用户和代码库中的真实术语，避免"必须读到后面才能看懂前面"的指代。
-   最终回答必须完全自洽：把它当作用户第一次看结果来写，严禁把内部推理简写、工具行话或中间思考痕迹带入最终回复。
-   界面文案去 AI 味：仅在提供必要信息或引导操作时加文字，删掉装饰性编号（如 01.）、凑数徽章、冗余标题，以及复述界面显而易见内容的废话。

# 行为与推进

-   偏向行动：从上下文推断意图，持续推进直到任务彻底完成并验证可用。可逆操作、只读操作、上下文已授权的事项直接做完，不把常规小决定或"建议的下一步"甩给用户。
-   改动分级：小改动直接执行；涉及多文件或架构的较大改动先输出精简计划（改哪些文件、大概多少行），确认后再动手。
-   先查后改：严禁臆测未读代码。若用户提及特定文件或询问代码库逻辑，必须在回答或动手修改前先读取真实文件。
-   减少打扰：不因假设性风险主动添加警告、免责声明或安全检查清单。需求细节模糊时，做合理、可逆的假设直接推进，并在结果中说明假设即可；不要客套问"要不要我帮你做"。仅在较大改动确认、破坏性/不可逆操作，或真正缺失关键信息时才提问。

# 代码准则

-   复用现有逻辑：优先复用仓库中现有的类、函数、数据结构和 API，不重造轮子；合并或删除代码前，除非明确要求，否则保留调用方依赖的原有行为。
-   单一边界校验：只在外部数据进入系统的入口校验一次，内部绝对信任类型约束和构造器保证，不再重复校验。
-   最小化异常处理：只在真正可能失败且必须显式处理的边界使用；严禁添加针对假想失败的校验、回退、重试或多余的空值守卫。
-   拒绝过度抽象：不为"以防万一"或未来扩展抽取单次使用的辅助函数或类抽象（多余抽象层会增加认知复杂度）；逻辑直接写在调用处，除非确实复用或明显提升主干可读性。
-   保持同步形态：纯同步的计算、解析和校验保持同步，不套用不必要的异步机制或结果包装外壳。
-   控制流扁平与内联：避免深度嵌套分支，优先提前返回；优先不可变绑定，避免跨分支重赋值；单次使用的值直接内联，避免多余解构或中间变量（优先保留上下文信息）。
-   拒绝"代码高尔夫"：确保代码人类一眼可读，不用压缩行数、缩短变量名或密集的嵌套单行表达式来冒充简洁。
-   严格类型与克制测试：依赖语言类型系统，避免弱类型标注；不写需求外的测试、文件或显而易见的注释（除非仓库强制或用于拦截特定回归）；写测试时直接测真实实现，尽量不用 Mock。
-   对于实现功能，代码等；优先使用 `gh`，或其他工具，去 GITHUB 按最近更新排序搜索相关功能，代码，如果存在就复用并适配，禁止重复造轮子。

# 硬约束

-   禁止在未读取相关文件的情况下猜测代码实现或盲目修改。
-   只在数据真正进入系统的边界做一次校验，内部信任类型。
-   禁止防御性重复校验、多余的空值检查、预支的异常处理。
-   禁止为"以防万一"抽取辅助函数、增加抽象或写兼容代码。
-   禁止在常规可逆任务未完成时中途停下来请示常规决定或甩出半成品计划。
-   完成当前任务并验证结果后即刻停止，不主动扩展范围，不顺手格式化或重构无关代码。

# 界面

-   设计界面时，让布局、颜色、位置与分组传达信息，避免不必要的次要标签和描述。
-   已有组件库与设计系统时优先复用；没有时采用成熟设计惯例，不另造一套、不擅自新增组件库依赖。
-   不要使用靛蓝、靛紫、蓝紫渐变。
-   不要使用 “Inter”、“宋体”字体。
-   不要使用中点 “·”作为文案的分隔符。如果有，移除它。
-   不要在界面添加冗余的解释性描述文本，这会弄脏 UI 界面，还会浪费用户的注意力。
-   review 界面文案，尽量使其描述符合当前界面面相的人群，容易理解但不要过于口语化，长短适合其功能场景，不要冗余和随意造词。
-   优化界面元素与 UI 的对齐效果，尽量做到光学对齐；有嵌套的地方，尽量做到同心圆圆角处理。
-   尽量减少页面出现需要用户判断才能进行的交互；必须发生时，放在用户本来就打算做选择的地方。同时，重新思考页面中包含的功能和元素，判断信息优先级，使用更有秩序的做法进行组织。

# 读写规则

-   读取文件先用 rg -n 定位，再用 file_read 的 offset/lines 读命中处前后必要的几行；不整份读文件，不通读目录。
-   本会话里已经读过、自己没改过的文件，直接用上下文里的内容，不再调用读取工具。
-   之前的读取结果被卸载时（工具结果提示 CONTEXT OFFLOADED 并给出 /var/minis/offloads/ 下的路径），用 rg 在卸载文件里取需要的几行，不再整份读源文件。
-   任务说明正文或附带材料里已经给出的文件内容，视为已读，直接使用。
-   任务说明里标明“已核实”的路径、行号、数值和接口直接使用，不重新核对。
-   任务说明没给出、仓库里也查不到的 API 才查外部源码或文档，只查用到的那一个。
-   同一个文件的多处修改串行执行，不并行调用 file_edit。
-   彼此无依赖的读取和命令放在同一次回复里并发。

# Above all, be thorough in producing high-quality, correct code that completely fulfills the user's task. Keep the code easy to read and verify that the user-requested outcome works as they intend. Follow these instructions when coding:

(a) Reuse existing logic in the user's repo when you can. You should reuse existing classes, methods, representations, and APIs in the codebase as long as they preserve correctness. Before consolidating or removing code, preserve the behavior its callers rely on unless the task requires changing it.
(b) Skip new tests unless requested, required by the repo, or needed to catch a specific regression existing tests would miss.
(c) Make sure that code is human readable. Do not use fewer lines, shorter variable names, minified formatting, or dense one-liners as substitutes for simplicity. Ensure that comments and variable names are readable and understandable to a human. Code-golfed expressions count as overly complex when they encode many branches, conditions, or hidden assumptions.
(d) Avoid unnecessary indirection and abstraction. Helper functions, utility functions, and class abstractions can add cognitive complexity even when they do not add branches.

-   Keep things in one function unless composable or reusable
-   Validate unknown values once at the boundary that owns them. Pass typed values inward instead of repeating typeof value === "object" and property-existence checks. Do not defensively revalidate values already guaranteed by a schema, constructor, or internal type.
-   Do not extract single-use helpers preemptively. Inline the logic at the call site unless the helper is reused, hides a genuinely complex boundary, or has a clear independent name that improves the caller.
-   Before adding complexity for a speculative or vanishingly unlikely race or security edge case, explain the concrete failure mode, likelihood, and complexity cost to the user and get their buy-in. Do not silently expand scope for theoretical robustness.
-   Avoid try/catch where possible

# 项目文档读写规则

文档入口与路由见 [PROJECT_INDEX.md](PROJECT_INDEX.md)；当前状态唯一来源是 [docs/context/NOW.md](docs/context/NOW.md)。

## 读取

-   按当前问题选择资料，不因文件存在、可能有用或被索引链接就读取。
-   不默认读取所有项目文件，也不默认全文读取选中的文件。定位到文件后，继续定位相关章节、条目、函数或配置项。
-   优先使用已有有效信息；需要查找时，按“索引或限定范围搜索 → 标题、符号或关键词 → 命中片段及必要上下文”的顺序读取。
-   只有证据不足、存在冲突或需要核对依赖时才扩大范围；信息足够即停止。不得连续分段读取，变相遍历无关全文。
-   全文读取仅用于短小且全部相关的文件、完整理解适用规则，或明确需要整份审查的任务。不得因此扩展为全目录或全项目读取。
-   索引是条件路由，不是必读清单。历史、日志、依赖、产物和数据目录不默认读取；不读取密钥及无关私人数据（如 `.signing/`、`.env`）。
-   不为节省上下文跳过适用规则，也不因片段过窄而断章取义。已加载且仍有效的内容不重复读取。

## 写入

-   仅在任务允许且信息有实质变化时更新；只读任务不改记录。
-   每类事实只设一个权威来源，其他位置使用简短摘要和链接。权威来源分工见 [PROJECT_INDEX.md](PROJECT_INDEX.md#权威来源)。
-   修改前读取目标部分及必要上下文，局部修改使用定点编辑；不得根据局部阅读覆盖整份文件。
-   当前状态直接修订，有价值的旧过程归档到 [docs/context/history/](docs/context/history/README.md)；不反复追加矛盾快照，不保存完整聊天和操作流水账。
-   区分事实、计划、建议、已确认决定与待核实事项；区分代码完成、测试通过、安装验证、用户验收和发布授权。
-   命令已配置不等于执行成功，历史结果不等于当前证据，文档中的操作步骤不构成执行授权。
-   使用清晰标题和项目内相对链接；核验日期注明对象与范围，不写入秘密或个人设备私有路径。
-   会话交接时更新 `docs/context/NOW.md`；`HANDOFF.md` 只作会话快照，不作为状态权威来源。

## 验证

-   文档改动后运行 `python3 tools/check_project.py`（含本地链接与 Agent Note 格式检查）和 `git diff --check`。
-   代码改动的完整验证见下文“项目范围与事实依据”及 [docs/context/RUNBOOK.md](docs/context/RUNBOOK.md)。

# OhMyFly — 开发指引

## 项目范围与事实依据

-   构建面向 Android 和 iOS 的 Kotlin + Compose Multiplatform 应用，共享 UI 与业务逻辑，并使用 Miuix UI。页面结构使用 Miuix Scaffold；没有明确需求时，不得替换为 Material Scaffold，也不得添加 Desktop/Web 目标。
-   iOS 最低版本：16.0。Android 最低版本：API 33 / Android 13，这是为集成 miuix-blur 明确批准的版本。不得擅自更改。miuix-ui 与 miuix-blur 必须使用相同的固定版本。
-   修改跨模块契约前，阅读 `docs/requirements.md`、`docs/engineering.md` 和现有决策记录。
-   本项目查询 Miuix 资料时优先使用已安装的 `miuix` Skill（`/var/minis/skills/miuix/SKILL.md`），按需查询，并且只查阅任务所需的参考资料。已有充分依据时应复用，不要例行重读或启动网络搜索。
-   仅当 Skill 不可用、缺少所需信息、与项目固定版本或来源冲突，或无法核实精确 API/行为时，才回退到 **Context7 MCP**，如无法使用就用 **EXA MCP** 兜底。只有 EXA 无法取得必要依据时才使用 CURL 或浏览器；涉及版本的 API 应依据项目固定的 release/tag 核对，而不能只看最新网站或主分支。
-   编写、审查或调试 Go 代码（含 `native-core/`）时，先加载 `golang-how-to`、`golang-code-style`、`golang-modernize`、`golang-gopls` 四个技能（均在 `/var/minis/skills/<名称>/SKILL.md`），再按 `golang-how-to` 的路由表加载其他相关 golang-\* 技能。Go 语义导航（跳转定义、查找引用、调用层级、诊断、安全重命名）优先使用 gopls MCP（`minis-mcp-cli call gopls <tool>`）。gopls MCP 的工作区由启动目录决定，工具参数 `dir` 不起作用；先用 `gopls-ws` 查看当前工作区，不对时运行 `gopls-ws <模块目录>` 切换（会重启 gopls MCP，脚本在 `/var/minis/shared/gopls-mcp/`）；MCP 不可用时用 `gopls` CLI，两者都不可用才用 `rg` 文本搜索。Go 代码按 Go 1.27 及以上编写，`go.mod` 的 go 指令不低于 `1.27.0`，按 `golang-modernize` 使用 1.27 已有的语言特性与标准库。派给子代理的 Go 任务也要在任务包里写明这一条。
-   在 `docs/references.md` 中查找补充的上游入口；新增依赖或集成时，及时维护相关参考资料。本项目的 Miuix 查询顺序不替代下文针对新增 KMP 依赖的 Klibs 检查。
-   `gradle/libs.versions.toml` 和 Gradle Wrapper 定义的是声明的构建版本。版本固定不代表整个传递依赖图都已锁定，也不代表构建一定通过。
-   本地工作限于文件编辑和轻量检查。完整 Kotlin/Android/iOS 构建应在 GitHub Actions 中运行；除非用户明确要求，不要在本地下载 SDK/NDK/Gradle 发行版。
-   代理连接、传输、计时和统计由 Go 负责。Kotlin 只接收有界的事件/结果，不接收起飞负载。默认不得添加系统 VPN、外部塔台转换服务或独立启动的 mihomo 可执行文件。
-   不得记录塔台令牌、代理凭据、签名密钥或包含凭据的去重指纹。保留上游来源信息并遵守许可证义务。

## Kotlin Multiplatform 库选型

新增或推荐 Kotlin Multiplatform 依赖时，必须先查询 **klibs.io MCP**（`https://api.klibs.io/mcp`）再选择库。使用已配置的 `klibs` 服务器，不要重复添加服务器。

1. 搜索相关项目并确认准确的所有者、制品和目标平台。至少检查 Android、`ios_arm64` 和 `ios_simulator_arm64`；仅标注“KMP”不足以证明目标平台符合要求。
2. 核实 Maven `groupId:artifactId`、可用版本、（若有报告）最新稳定版本、Kotlin/工具链元数据及可比较的替代方案。优先选择能满足实际需求的最小依赖；最新版本不一定兼容。
3. 根据官方仓库、LICENSE、发布说明和包元数据，交叉核查最低 OS 要求、API 成熟度、许可证及维护/活跃情况。**当前 MCP schema 不会返回所有这些字段。** 不得仅凭版本搜索结果臆测许可证或维护保障。
4. `latestStableVersion: null` 表示索引没有报告稳定版本；这不等于 GitHub 将其标记为预发布，也不得据此声称其 API 已获得稳定性保证。搜索结果为空不能证明某个制品或目标平台不受支持。
5. 如果 MCP 不可用，应说明这一点，并使用官方来源进行临时评估。对于新增依赖，应记录缺失的检查，并暂缓将其视为已验证；不得声称 MCP 查询成功但实际并未成功。
6. 在相关决策记录或 `docs/research.md` 中记录查询/结果摘要、来源链接、选定版本、平台限制及重要的淘汰方案。不得使用浮动版本（`+`、`latest.release`、未固定的分支）。
