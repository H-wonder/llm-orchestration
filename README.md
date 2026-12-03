# 第四轮：LLM 自主生成可执行编排

本仓库是第四轮任务的提交仓库。核心方法是让 LLM 直接生成完整的
`{meta,nodes,edges}` 结构，由 `StructureExecutor` 执行；节点顺序、过滤条件、
循环体、API 端点、URL/body 和变量传递都由 LLM 在生成阶段决定。

**主结果全部由 LLM 生成，未使用上一轮人工流程。**
`manual` / `hybrid` 只作为对照与可选兜底。

完整设计、实现与结果见根目录的 [`round4-report.pdf`](round4-report.pdf)。

## 项目链接

- 后端：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow-spring-boot
- 前端：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow-platform
- 前端编排框架：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow-visual
- 后端 rsi 编排框架：https://github.com/H-wonder/llm-orchestration/tree/main/rsi-flow

## 我解决的问题与本人工作

这周解决的核心问题是：原来的 LLM 编排只能生成线性 FlowConfig，遇到循环/分支就失败；
我把它推进到“LLM 直接生成带循环/分支的可执行结构”。

做法是新增 `llm-structure`：LLM 自己输出完整的 `{meta,nodes,edges}`，由
`StructureExecutor` 用独立的 `vars` 执行。节点顺序、过滤条件、循环体、API 端点、
URL/body、变量传递都由 LLM 在生成阶段决定；执行阶段只做确定性操作，不再调用模型。

效果（干净 bridge，执行后读 `/score`）：

- `hr.monday_onboarding_pipeline`：LLM 生成
  `fetch → rows → filter → loop(2 轮) → create → update`，**1.0（4/4）**；
- `simple.mailchimp_add_subscriber`：**1.0（1/1）**；
- `simple.email_sf_contact_phone_update`：LLM 生成
  `gmail → regex → Salesforce → branch → PATCH`，**1.0（1/1）**；
- `finance.revenue_recognition`（未参与调参）：LLM 生成
  `fetch → rows → filter → loop(compute+append+collect) → encode → send`，**1.0（3/3）**。

同一道 hr 任务上，“人工结构摘要 + FlowConfig”只有 **0.25（1/4）**，LLM 生成结构
**1.0（4/4）**，人工结构直接执行也是 **1.0（4/4）**。LLM 自主生成已经追平人工编排。

具体做了四块：

1. **数据集接入**：bridge 的 `/task`、`/tool`、`/score`、`/state` 全部接通；新增 7 个
   数据集 skill（API_SEARCH、API_FETCH、BASE64_ENCODE、JSON_GET、REGEX_GET、FORMAT、LOOP）。
2. **LLM 结构生成**：新增 `llm-structure` 模式、生成 prompt（节点类型表 + 12 条通用规则 +
   few-shot）、API 端点预检索（按方法意图排序）和资源 id 发现（从 `/state` 取表 id/标题）。
3. **结构执行器**：沿用上一轮节点库并新增 `regex`；循环/分支用独立 `vars`，不受引擎共享
   scope 影响；修复了 `compute.totalOut` 没写循环 `state` 的问题。
4. **人工结构干预**：`manual` 直接执行；`hybrid` 先执行上一轮结构，1.0 直接返回，
   否则把结构作为先验交给 LLM；`llm+prior` 作为负对照。人工结构是“对照 + 兜底 + 先验”，
   不是主结果。

## 对照任务条目的验收证据

1. **把数据集搬上去——已完成。**
   bridge 提供四个接口：`/task` 返回任务描述和允许的工具；`/tool` 调 `api_search`、
   `api_fetch`、`base64_encode` 等；`/score` 返回得分和逐条断言；`/state` 提供资源 id。
   新增 7 个 skill：API_SEARCH、API_FETCH、BASE64_ENCODE、JSON_GET、REGEX_GET、
   FORMAT、LOOP。4 道任务都从 `/task` 取任务、`/tool` 调工具、执行后读 `/score`；
   每次跑之前重启 bridge，保证干净状态。

2. **用 LLM 进行原子流程/skill 编排并且产出结果——已完成。**
   `llm-structure` 让 LLM 直接输出 `{meta,nodes,edges}`，`StructureExecutor` 用独立
   `vars` 执行。hr 任务里 LLM 生成：`fetch`（Sheets values）→ `rows` →
   `filter`（`item.Type != 'Contractor' and item.Notes == ''`）→
   `loop`（body: create/set_status/set_start_date，2 轮）→ 两个 Monday item。
   执行结果：4 行数据过滤剩 2 个（排除承包商 Mei-Ling 和备注延后的 Derek），
   循环 2 轮创建 2 个 item，4/4 通过、1.0。
   mailchimp 1.0（1/1）；email 1.0（1/1）；finance 1.0（3/3，未调参）。
   主结果没有提供 `priorTask`/`priorStructure`；节点顺序、过滤条件、循环体、端点、
   URL/body 都由 LLM 生成；生成阶段每道题 1 次 LLM，执行阶段 0 次。

3. **用上周设计的人工结构干预编排过程——已完成，三种干预方式都实际跑过。**
   - `manual` 直接执行：把 `structures/` 里的 hr 结构交给 `StructureExecutor`，
     不生成、不调用模型；返回 `run.status=OK、score=1.0、assertions=4/4、
     loop1 迭代 2 轮`。
   - `hybrid` 运行时干预：`meta.priorTask=hr.monday_onboarding_pipeline`，
     `loadPriorStructure` 从 `structures/` 读同名 JSON，先执行并读 `/score`；
     1.0 直接返回 `mode=hybrid-manual`，不再调用 LLM。hr 返回 1.0/4/4，
     finance 返回 1.0/3/3，均为 0 次模型调用。只有 `score<1.0` 才把该结构作为先验
     注入生成 prompt，走 `hybrid-llm`；这条兜底分支已经实现，但本轮没有遇到需要
     触发的任务，所以没有单独分数。
   - `llm+prior` 先验注入对照：把人工结构摘要放进 FlowConfig prompt，同题 0.25（1/4）；
     说明只给文字摘要不够，结构必须进入可执行层（`llm-structure` 同题 1.0）。
   同一道 hr 任务的结果：`manual 1.0`、`hybrid 1.0`、`llm+prior 0.25`、
   `llm-structure 1.0`。这组对照说明人工结构的作用是“可执行对照 + 运行时兜底 +
   生成先验”，不是替代 LLM；主结果（第 2 条）不使用任何 `priorTask`。

4. **（学有余力）全数据集测试、结构检索——部分完成。**
   做了 4 道题的泛化测试（含 1 道未调参的 finance：第一次 2/3，修复执行器后同一结构
   复跑 1.0/3/3），但还没有全数据集统计；`hybrid` 目前按 `priorTask` 取同名结构，
   还没有实现“任务描述→相似结构”的检索。没有全数据集和检索的通过率证据。

5. **（学有余力）进化方法——未开始，没有证据。**

仓库与复现：

- 仓库：https://github.com/H-wonder/llm-orchestration
- 最新提交 `0202f17`；主要提交：`b650721`（数据集接入与 LLM 编排）、`ae92bca`
  （finance 泛化与 totalOut 修复）、`3efa1d2`、`a212822`（报告流程与实例）、
  `0202f17`（删除局限章节）。
- 报告：仓库根目录 `round4-report.pdf`（6 页）。
- 关键代码：`rsi-flow-spring-boot/core-flow/.../Run/code/FlowCodeRun.java`
  （模式、生成 prompt、预检索、hybrid）；`.../Run/structure/StructureExecutor.java`
  （结构执行、regex、totalOut 写 loop.state）；`bridge/world_bridge.py`。
- 构建：`mvn -s settings-vendor.xml clean package -DskipTests`；启动后端、bridge 和
  发起 `llm-structure` 的 curl 见下方“快速启动”。

## 失败、负结果或尚未解决的问题

1. **最大的弯路：一开始想在不改执行模型的前提下让 FlowConfig 支持循环。**
   试过用 `FLOW_LOOP` 包装 body、给每个节点加独立 scope、把人工结构摘要塞进 prompt；
   结果 `FLOW_LOOP` 两轮都用了第一个 item（0.5），`llm+prior` 只创建第一个 item（0.25）。
   这些失败花了不少时间，但把根因定位清楚了：引擎共享 scope + FlowConfig 线性链，
   继续按 skill 打补丁不可持续。后来改成 LLM 生成 `{meta,nodes,edges}`、由
   `StructureExecutor` 用独立 `vars` 执行，循环才一次跑通。
   教训：先判断执行模型是否支持目标语义，再决定在哪一层改；不要在错误的抽象上做局部优化。
2. **finance 第一次 2/3：生成结构是对的**（两条排期行 10,000、6,000 都正确），
   但汇总邮件总额为空。根因是 `compute.totalOut` 只写全局 `vars`、没写 `loop.state`，
   而邮件模板读的是 `{{loop_loop1.state.grand_total}}`。这说明“生成对了”不等于
   “执行语义对了”；循环状态的契约必须作为节点语义的一部分，不能靠模板碰运气。
   修复后同一份生成结构复跑 1.0（3/3）。
3. **生成规则是被失败逼出来的**：hr 0.8（备注只 assert、没排除延后的 Derek）、
   hr 0.5（部门只写进 `column_values`）、mailchimp 0.0（用 PATCH 新增）、
   email 0.0（`extract` 没有模型配置）。修复分别是“备注指示必须用
   `filter`/`continueWhen` 排除”“关键字段拼进 `item_name`”“新增用 POST 集合端点”
   “`regex` 替代 `extract`”，每条都是任务无关的通用约束，在别的任务上复用；
   这比针对单题打补丁更值。
4. **评估范围是最大的未解决风险**：只有 4 道题（1 道未调参），不能代表整体通过率；
   没有全数据集统计，没有结构检索；`hybrid` 只在“任务已知/同名结构存在”时有效，
   不能算自主干预。如果只看这 4 道题，结论会偏乐观。
5. **还没解决**：资源发现只覆盖 Sheets/Drive；`extract` 执行期需要模型配置；
   任务 5 未开始。

下一步：

1. 补任务 4：用 `llm-structure` 跑更多未见任务，统计通过率；实现结构检索
   （任务描述 → top-k 相似人工结构），替代按 `priorTask` 取同名结构。
2. 补任务 5：在已有结构上让 LLM 提出修改，并用 `/score` 验证进化前后差异。
3. 完善其他应用的资源发现和 `extract` 的可选配置，把“执行阶段 0 模型调用”作为默认约束。

## AI 与他人帮助及核实方式

AI（Claude Code）帮我读代码、起草结构执行器/生成 prompt、写报告和 README；方法选择和
验收判断由我确认：结构 schema、节点库、12 条通用规则、哪些任务算通过，都是按实际
`/score` 结果决定的。

核实方式：

1. 每个分数都来自 bridge 的 `/score`；任务前重新启动 bridge，保证干净状态；
2. 用于验证的生成 JSON 是 LLM 实际输出，不是手写示例；执行表对应实际节点输出
   （4 行 → 2 个 → loop 2 轮 → 2 个 item）；
3. 关键修复（`totalOut` 写 `loop.state`、`regex` 节点、端点排序）都有修复前后分数对照；
4. 仓库构建用 `mvn -s settings-vendor.xml clean package -DskipTests` 实际验证；
   README 的启动命令按仓库结构核对；
5. API key、数据库密码没有写进仓库或提交材料。

## 实测结果

干净 bridge、`gpt-5.6-sol`、`generationEffort=high`，执行后读取 bridge `/score`。
下表前四行是 LLM 自主生成的结果，后四行是对照：

| 任务 | 模式 | score | 断言 | 说明 |
|---|---|---:|---:|---|
| `hr.monday_onboarding_pipeline` | `llm-structure` | **1.0** | 4/4 | 含 loop，2 轮 |
| `simple.mailchimp_add_subscriber` | `llm-structure` | **1.0** | 1/1 | 单步 |
| `simple.email_sf_contact_phone_update` | `llm-structure` | **1.0** | 1/1 | Gmail → Salesforce |
| `finance.revenue_recognition` | `llm-structure` | **1.0** | 3/3 | 未调参，含 loop/compute |
| `hr.monday_onboarding_pipeline` | `llm+prior` | 0.25 | 1/4 | 对照：FlowConfig 只能串线性链 |
| `hr.monday_onboarding_pipeline` | `manual` | 1.0 | 4/4 | 对照：人工结构上界 |
| `hr.monday_onboarding_pipeline` | `hybrid-manual` | 1.0 | 4/4 | 可选兜底 |
| `finance.revenue_recognition` | `hybrid-manual` | 1.0 | 3/3 | 可选兜底 |

`hr` 任务由 LLM 自主生成
`fetch → rows → filter → loop(2 轮) → create → update`；`email_sf` 任务生成
`gmail list → loop → get → regex → Salesforce query → branch → PATCH`。
`hybrid` 模式会先执行上一轮的人工结构，1.0 直接返回；否则把该结构作为先验
交给 LLM 生成。

## 仓库结构

| 目录 | 说明 |
|---|---|
| `rsi-flow-spring-boot/` | 后端：`FLOW_RUN` 四/五种模式、结构执行器、数据集 skill、GPT 客户端 |
| `rsi-flow/` | 工作流引擎（动态注册、`getFlows`、scope 相关改动） |
| `rsi-flow-platform/` | 前端平台（本轮未改，保持可构建） |
| `rsi-flow-visual/` | 画布组件库（本轮未改） |
| `automationbench/` | AutomationBench 数据集与 bridge 依赖 |
| `bridge/` | WorldState bridge 启动脚本 |
| `structures/` | 12 道任务的人工结构（上一轮产出，本轮作为 `manual`/`hybrid` 输入） |
| `harness/` | 结构执行与结果汇总脚本 |

## 快速启动

### 1. 后端

```bash
cd rsi-flow-spring-boot

# 起 MySQL（本机已有 MySQL 可跳过）
docker compose up -d mysql

# 构建（仓库自带 libs/maven-repo，settings-vendor.xml 让它生效）
export JAVA_HOME=/usr/lib/jvm/java-8-openjdk-amd64
mvn -s settings-vendor.xml clean package -DskipTests

# 启动
java -jar core-starter/target/core-starter-1.0.0-executable.jar \
  --spring.profiles.active=test \
  --eureka.client.register-with-eureka=false \
  --eureka.client.fetch-registry=false
```

默认连接 `127.0.0.1:3306/flowtest`（用户名/密码 `flowtest`），可用
`SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` /
`SPRING_DATASOURCE_PASSWORD` 覆盖。仓库自带
`libs/maven-repo/` 作为私有依赖的兜底，`settings-vendor.xml` 负责让 Maven
使用它；因此没有内网 `settings.xml` 也可以构建。有内网仓库时，可改用
`-s /path/to/settings.xml`。构建前先 `clean`，避免 IDE 写入的坏 class 被打包。

### 2. 任务 bridge

```bash
cd automationbench
uv run --project . python ../bridge/world_bridge.py \
  --domain hr --task hr.monday_onboarding_pipeline --port 8765
```

### 3. 发起 `llm-structure`

```bash
curl -s http://127.0.0.1:39910/api/engine/flow \
  -H 'Content-Type: application/json' -d '{
    "flowId": "@com.horsecoder.common.whuTalent.flowTesting.core/FLOW_RUN",
    "params": {"structure": "{\"meta\":{\"mode\":\"llm-structure\",
      \"bridge\":\"http://127.0.0.1:8765\",
      \"task\":\"hr.monday_onboarding_pipeline\"}}"}
  }'
```

`hybrid` 模式把 `mode` 换成 `hybrid`，并加 `"priorTask":"hr.monday_onboarding_pipeline"`。

## 模型配置

`llm` / `llm-structure` 的生成调用使用
`core-integration/src/main/resources/gpt-key/key.json`。该文件不在仓库中，
需自行创建并保持 gitignored：

```json
{
  "url": "https://intlapi.thingo.com.cn/v1/chat/completions",
  "key": "<your-key>",
  "model": "gpt-5.6-sol",
  "reasoningEffort": "max",
  "generationEffort": "high",
  "thought": "IO",
  "prompts": [{"role": "system", "content": "Let's think step by step."}]
}
```

`extract` 节点需要额外的 `OPENAI_BASE_URL` / `OPENAI_API_KEY`；
本轮生成的结构优先使用 `regex` 等确定性节点，执行期不依赖模型。
