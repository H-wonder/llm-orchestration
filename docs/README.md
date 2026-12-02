# 第四轮任务提交与说明

本目录是第四轮（2026-12-01）的任务提交与说明报告。

- `round4-report.tex`：报告源文件（XeLaTeX + ctex）
- `round4-report.pdf`：编译后的 PDF（9 页）

报告覆盖本周任务 1–3：

1. AutomationBench 数据集接入；
2. LLM 自主编排（`llm` 生成 FlowConfig，`llm-structure` 生成 `{meta,nodes,edges}`）；
3. 人工结构干预：`manual` 直接执行、`hybrid` 先执行上一轮结构（1.0 直接返回，
   否则把结构作为先验交给 LLM），以及 `llm+prior` 对照。

实测结果：`hr.monday_onboarding_pipeline`、`simple.mailchimp_add_subscriber`、
`simple.email_sf_contact_phone_update` 三道任务经 `llm-structure` 均达到 1.0；
`hybrid-manual` 在 hr 与 `finance.revenue_recognition` 上分别为 1.0（4/4）和
1.0（3/3），均 0 次模型调用；`llm+prior` 为 0.25。

## 重新编译

```bash
cd docs/round4/docs
xelatex round4-report.tex
xelatex round4-report.tex
```

需要 TeXLive（含 ctex）、XeLaTeX，以及 Noto Serif/Sans CJK SC 字体。
