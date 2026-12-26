import { apiClient } from './client'
import type {
  ChatMessageView,
  ChatRequest,
  ChatResponse,
  ConversationSummary,
  ToolLogView,
} from '../types/api'

export const chatApi = {
  async sendMessage(payload: ChatRequest): Promise<ChatResponse> {
    const { data } = await apiClient.post<ChatResponse>('/api/chat', payload, {
      timeout: 60000,
    })
    return data
  },

  async listConversations(): Promise<ConversationSummary[]> {
    const { data } = await apiClient.get<ConversationSummary[]>(
      '/api/chat/conversations',
    )
    return data
  },

  async getMessages(conversationId: string): Promise<ChatMessageView[]> {
    const { data } = await apiClient.get<ChatMessageView[]>(
      `/api/chat/conversations/${encodeURIComponent(conversationId)}/messages`,
    )
    return data
  },

  async getToolLogs(): Promise<ToolLogView[]> {
    const { data } = await apiClient.get<ToolLogView[]>('/api/chat/tool-logs')
    return data
  },
}
