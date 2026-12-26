package com.twiggy.genie.mcp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Records MCP tool invocations into tool_call_logs for auditability and UI trace display.
 */
@Component
public class McpToolAuditLogger {

    private static final Logger log = LoggerFactory.getLogger(McpToolAuditLogger.class);

    private final JdbcTemplate jdbcTemplate;

    public McpToolAuditLogger(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void record(UUID userId, String toolName, String argsSummary, String resultSummary, String outcome, long durationMs) {
        if (userId == null) {
            return;
        }
        try {
            jdbcTemplate.update("""
                    INSERT INTO tool_call_logs (user_id, tool_name, arguments_json, result_summary, outcome, duration_ms)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, userId, toolName, truncate(argsSummary, 1000), truncate(resultSummary, 500), outcome, durationMs);
        } catch (Exception ex) {
            log.warn("Failed to persist tool_call_logs entry for {}: {}", toolName, ex.getMessage());
        }
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
