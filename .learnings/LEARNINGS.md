# Learnings

## [LRN-20250526-001] best_practice

**Logged**: 2026-05-26T12:00:00Z
**Priority**: medium
**Status**: pending
**Area**: config

### Summary
Prefer smart-explore (tree-sitter AST scanning via MCP) over full-file Read for code structure exploration.

### Details

**Context**: While analyzing the Mymeiri Android project, I repeatedly used `Read` to load entire Java files (~500+ lines) and XML layouts (~500+ lines) just to understand their structure. This wastes tokens on implementation details not yet needed.

**Correct workflow**:
1. `smart-explore` → scan file structure, methods, symbols (tree-sitter AST)
2. `smart-outline` → get layout XML structure (for layout files)
3. `Read` → only specific methods when deep logic inspection is actually needed

**Exception**: Files under ~200 lines can still be Read directly since the overhead is minimal.

### Suggested Action
Use this workflow proactively when exploring unfamiliar files. Smart-explore gives method signatures and structure without loading full implementation bodies.

### Metadata
- Source: conversation
- Related Files: app/src/main/java/com/mymeiri/rule/EditRuleDialog.java, app/src/main/res/layout/dialog_edit_rule.xml
- Tags: workflow, code-exploration, optimization, tree-sitter

## [LRN-20250527-002] correction

**Logged**: 2026-05-27T00:00:00Z
**Priority**: critical
**Status**: promoted
**Area**: config

### Summary
用户要求始终用中文回答，这是全局偏好，不限于某个项目。

### Details
用户反复强调需要中文回答，且要求这是全局设置，应用到所有项目和会话中。已经将这条规则写入 `~/.claude/CLAUDE.md` 全局配置文件中，这样在所有 Claude Code 会话中都会生效。

### Suggested Action
在所有会话中严格遵守中文回答规则。

### Metadata
- Source: user_feedback
- Related Files: ~/.claude/CLAUDE.md
- Tags: language, chinese, global-behavior
- Promoted: ~/.claude/CLAUDE.md

---
