package com.twiggy.genie.chat;

import com.twiggy.genie.chat.ChatDtos.ChatMessageView;
import com.twiggy.genie.chat.ChatDtos.ConversationSummary;
import com.twiggy.genie.chat.ChatDtos.ToolLogView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Persists multi-turn chat history and reads audit logs strictly scoped to authenticated users.
 */
@Repository("genieChatMemoryRepository")
public class ChatMemoryRepository {

    private final JdbcTemplate jdbcTemplate;

    public ChatMemoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void saveMessage(UUID userId, UUID conversationId, String role, String content) {
        jdbcTemplate.update("""
                INSERT INTO chat_messages (user_id, conversation_id, role, content)
                VALUES (?, ?, ?, ?)
                """, userId, conversationId, role, content);
    }

    public List<ChatMessageView> loadHistory(UUID userId, UUID conversationId, int limit) {
        List<ChatMessageView> latestDesc = jdbcTemplate.query("""
                SELECT id, role, content, created_at
                FROM chat_messages
                WHERE user_id = ? AND conversation_id = ?
                ORDER BY created_at DESC
                LIMIT ?
                """, (rs, i) -> new ChatMessageView(
                rs.getObject("id", UUID.class),
                rs.getString("role"),
                rs.getString("content"),
                rs.getObject("created_at", OffsetDateTime.class).toString()
        ), userId, conversationId, limit);

        return latestDesc.reversed();
    }

    public List<ConversationSummary> listConversations(UUID userId) {
        return jdbcTemplate.query("""
                SELECT DISTINCT ON (conversation_id)
                       conversation_id, content, created_at
                FROM chat_messages
                WHERE user_id = ?
                ORDER BY conversation_id, created_at DESC
                """, (rs, i) -> new ConversationSummary(
                rs.getObject("conversation_id", UUID.class),
                rs.getString("content"),
                rs.getObject("created_at", OffsetDateTime.class).toString()
        ), userId);
    }

    public List<ToolLogView> listToolLogs(UUID userId, int limit) {
        return jdbcTemplate.query("""
                SELECT id, tool_name, arguments_json, result_summary, outcome, duration_ms, created_at
                FROM tool_call_logs
                WHERE user_id = ?
                ORDER BY created_at DESC
                LIMIT ?
                """, (rs, i) -> new ToolLogView(
                rs.getObject("id", UUID.class),
                rs.getString("tool_name"),
                rs.getString("arguments_json"),
                rs.getString("result_summary"),
                rs.getString("outcome"),
                (Long) rs.getObject("duration_ms"),
                rs.getObject("created_at", OffsetDateTime.class).toString()
        ), userId, limit);
    }
}
