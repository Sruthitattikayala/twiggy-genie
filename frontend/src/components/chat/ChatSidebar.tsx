import { useState } from 'react'
import {
  Activity,
  History,
  MessageSquarePlus,
  RefreshCw,
  X,
} from 'lucide-react'
import type { ConversationSummary, ToolLogView } from '../../types/api'
import { formatTimestamp } from '../order/OrderTimeline'

interface ChatSidebarProps {
  conversations: ConversationSummary[]
  toolLogs: ToolLogView[]
  activeConversationId: string | null
  loadingHistory: boolean
  loadingLogs: boolean
  onSelectConversation: (conversationId: string) => void
  onNewChat: () => void
  onRefresh: () => void
  mobileOpen?: boolean
  onCloseMobile?: () => void
}

function outcomeBadgeClass(outcome: string): string {
  switch (outcome.toUpperCase()) {
    case 'OK':
      return 'bg-sage-soft text-sage'
    case 'BLOCKED':
      return 'bg-crimson-soft text-crimson'
    case 'NEEDS_CONFIRMATION':
      return 'bg-amber-soft text-amber-900'
    default:
      return 'bg-red-100 text-crimson'
  }
}

export function ChatSidebar({
  conversations,
  toolLogs,
  activeConversationId,
  loadingHistory,
  loadingLogs,
  onSelectConversation,
  onNewChat,
  onRefresh,
  mobileOpen = false,
  onCloseMobile,
}: ChatSidebarProps) {
  const [tab, setTab] = useState<'chats' | 'logs'>('chats')

  const sidebarBody = (
    <div className="flex h-full flex-col border-r border-border-warm bg-surface">
      {/* Header */}
      <div className="flex items-center justify-between gap-2 border-b border-border-warm p-3.5">
        <button
          type="button"
          onClick={() => {
            onNewChat()
            onCloseMobile?.()
          }}
          className="btn-primary flex-1 py-2 text-xs"
        >
          <MessageSquarePlus className="h-4 w-4" aria-hidden="true" />
          New Chat
        </button>

        <button
          type="button"
          onClick={onRefresh}
          className="rounded-xl border border-border-warm bg-cream p-2 text-muted transition hover:text-charcoal"
          aria-label="Refresh chat history and logs"
          title="Refresh"
        >
          <RefreshCw
            className={`h-4 w-4 ${loadingHistory || loadingLogs ? 'animate-spin' : ''}`}
            aria-hidden="true"
          />
        </button>

        {onCloseMobile && (
          <button
            type="button"
            onClick={onCloseMobile}
            className="rounded-xl p-2 text-muted hover:bg-cream-dark lg:hidden"
            aria-label="Close sidebar"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        )}
      </div>

      {/* Tabs */}
      <div className="grid grid-cols-2 border-b border-border-warm bg-cream/60 p-1 text-xs font-bold">
        <button
          type="button"
          onClick={() => setTab('chats')}
          className={`inline-flex items-center justify-center gap-1.5 rounded-lg py-1.5 transition ${
            tab === 'chats'
              ? 'bg-surface text-orange-primary shadow-xs'
              : 'text-muted hover:text-charcoal'
          }`}
        >
          <History className="h-3.5 w-3.5" aria-hidden="true" />
          Chats ({conversations.length})
        </button>
        <button
          type="button"
          onClick={() => setTab('logs')}
          className={`inline-flex items-center justify-center gap-1.5 rounded-lg py-1.5 transition ${
            tab === 'logs'
              ? 'bg-surface text-orange-primary shadow-xs'
              : 'text-muted hover:text-charcoal'
          }`}
        >
          <Activity className="h-3.5 w-3.5" aria-hidden="true" />
          MCP Logs ({toolLogs.length})
        </button>
      </div>

      {/* List */}
      <div className="flex-1 overflow-y-auto p-2.5">
        {tab === 'chats' ? (
          conversations.length === 0 ? (
            <p className="px-2 py-8 text-center text-xs text-muted">
              No saved conversations yet. Start chatting with Genie to save your history.
            </p>
          ) : (
            <ul className="space-y-1.5">
              {conversations.map((conv) => {
                const isActive = conv.conversationId === activeConversationId
                return (
                  <li key={conv.conversationId}>
                    <button
                      type="button"
                      onClick={() => {
                        onSelectConversation(conv.conversationId)
                        onCloseMobile?.()
                      }}
                      className={`w-full rounded-xl border p-2.5 text-left transition ${
                        isActive
                          ? 'border-orange-primary/40 bg-orange-soft'
                          : 'border-transparent hover:bg-cream'
                      }`}
                    >
                      <p className="line-clamp-2 text-xs font-semibold text-charcoal">
                        {conv.lastMessage || 'Conversation'}
                      </p>
                      <p className="mt-1 text-[10px] font-medium text-muted">
                        {formatTimestamp(conv.updatedAt)}
                      </p>
                    </button>
                  </li>
                )
              })}
            </ul>
          )
        ) : toolLogs.length === 0 ? (
          <p className="px-2 py-8 text-center text-xs text-muted">
            No MCP tool executions logged yet.
          </p>
        ) : (
          <ul className="space-y-2">
            {toolLogs.map((log) => (
              <li
                key={log.id}
                className="rounded-xl border border-border-warm bg-cream/60 p-2.5 text-[11px]"
              >
                <div className="flex items-center justify-between gap-2">
                  <code className="font-mono font-bold text-charcoal">
                    {log.toolName}
                  </code>
                  <span
                    className={`rounded-full px-1.5 py-0.5 text-[10px] font-bold ${outcomeBadgeClass(log.outcome)}`}
                  >
                    {log.outcome}
                  </span>
                </div>
                {log.resultSummary && (
                  <p className="mt-1 line-clamp-2 text-muted">{log.resultSummary}</p>
                )}
                <div className="mt-1 flex items-center justify-between text-[10px] text-muted">
                  <span>{log.durationMs != null ? `${log.durationMs} ms` : ''}</span>
                  <span>{formatTimestamp(log.createdAt)}</span>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )

  return (
    <>
      {/* Desktop sidebar */}
      <aside className="hidden h-full w-72 shrink-0 lg:block" aria-label="Conversation history">
        {sidebarBody}
      </aside>

      {/* Mobile drawer */}
      {mobileOpen && (
        <div
          className="fixed inset-0 z-50 flex bg-charcoal/50 backdrop-blur-xs lg:hidden"
          onClick={onCloseMobile}
        >
          <div
            className="h-full w-80 max-w-[85vw] shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            {sidebarBody}
          </div>
        </div>
      )}
    </>
  )
}
