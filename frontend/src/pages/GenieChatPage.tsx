import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  AlertCircle,
  CheckCircle2,
  Loader2,
  Menu,
  RotateCcw,
  Send,
  ShieldCheck,
  ShoppingBag,
  Sparkles,
} from 'lucide-react'
import { chatApi } from '../api/chatApi'
import { catalogApi } from '../api/catalogApi'
import { parseApiError } from '../api/client'
import { useProfile } from '../context/ProfileContext'
import { useCart } from '../context/CartContext'
import { useCelebration } from '../context/CelebrationContext'
import type {
  AlternativeSuggestion,
  ConversationSummary,
  MenuItemDto,
  OrderView,
  PreviewResponse,
  RestaurantDto,
  ToolLogView,
  ToolTraceEntry,
} from '../types/api'
import { extractCatalogIds } from '../utils/entityParser'
import { formatDietLabel, formatINR } from '../utils/format'
import { ChatSidebar } from '../components/chat/ChatSidebar'
import { MessageBubble } from '../components/chat/MessageBubble'
import { ChatDishCards } from '../components/chat/ChatDishCards'
import { ChatOrderConfirm } from '../components/chat/ChatOrderConfirm'
import { SuggestedPrompts } from '../components/chat/SuggestedPrompts'

interface UIMessage {
  id: string
  role: 'USER' | 'ASSISTANT' | 'SYSTEM' | string
  content: string
  createdAt?: string
  toolTrace?: ToolTraceEntry[]
  promptInjectionDetected?: boolean
  degraded?: boolean
  alternatives?: AlternativeSuggestion[]
  dishes?: MenuItemDto[]
  restaurants?: RestaurantDto[]
  pendingPreview?: PreviewResponse | null
}

export function GenieChatPage() {
  const { profile } = useProfile()
  const { cart, itemCount, setCart, addItem, refreshCart } = useCart()
  const { celebrateOrderPlaced } = useCelebration()
  const navigate = useNavigate()

  const [conversations, setConversations] = useState<ConversationSummary[]>([])
  const [toolLogs, setToolLogs] = useState<ToolLogView[]>([])
  const [activeConversationId, setActiveConversationId] = useState<string | null>(null)
  const [messages, setMessages] = useState<UIMessage[]>([])

  const [input, setInput] = useState('')
  const [sending, setSending] = useState(false)
  const [loadingHistory, setLoadingHistory] = useState(false)
  const [loadingLogs, setLoadingLogs] = useState(false)
  const [loadingThread, setLoadingThread] = useState(false)
  const [sidebarOpen, setSidebarOpen] = useState(false)

  const [error, setError] = useState<string | null>(null)
  const [lastFailedPrompt, setLastFailedPrompt] = useState<string | null>(null)
  const [toast, setToast] = useState<{ type: 'ok' | 'err'; text: string; orderId?: string } | null>(
    null,
  )

  const scrollEndRef = useRef<HTMLDivElement | null>(null)

  const loadSidebarData = useCallback(async () => {
    setLoadingHistory(true)
    setLoadingLogs(true)
    try {
      const [convList, logList] = await Promise.all([
        chatApi.listConversations(),
        chatApi.getToolLogs(),
      ])
      setConversations(convList)
      setToolLogs(logList)
    } catch {
      // Non-fatal; user can still chat even if history refresh fails
    } finally {
      setLoadingHistory(false)
      setLoadingLogs(false)
    }
  }, [])

  useEffect(() => {
    void loadSidebarData()
  }, [loadSidebarData])

  useEffect(() => {
    scrollEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, sending])

  const showToast = (
    type: 'ok' | 'err',
    text: string,
    orderId?: string,
  ) => {
    setToast({ type, text, orderId })
    window.setTimeout(() => setToast(null), 5000)
  }

  const selectConversation = async (conversationId: string) => {
    setActiveConversationId(conversationId)
    setLoadingThread(true)
    setError(null)
    setLastFailedPrompt(null)
    try {
      const history = await chatApi.getMessages(conversationId)
      setMessages(
        history.map((m) => ({
          id: m.id,
          role: m.role,
          content: m.content,
          createdAt: m.createdAt,
        })),
      )
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setLoadingThread(false)
    }
  }

  const startNewChat = () => {
    setActiveConversationId(null)
    setMessages([])
    setError(null)
    setLastFailedPrompt(null)
  }

  const hydrateMentionedEntities = async (replyText: string) => {
    const { dishIds, restaurantIds } = extractCatalogIds(replyText)
    const [dishResults, restResults] = await Promise.all([
      Promise.allSettled(dishIds.map((id) => catalogApi.getDish(id))),
      Promise.allSettled(
        restaurantIds.map((id) =>
          catalogApi.getRestaurant(id, { userCity: profile?.city || undefined }),
        ),
      ),
    ])

    const dishes = dishResults
      .filter((r): r is PromiseFulfilledResult<MenuItemDto> => r.status === 'fulfilled')
      .map((r) => r.value)
    const restaurants = restResults
      .filter((r): r is PromiseFulfilledResult<RestaurantDto> => r.status === 'fulfilled')
      .map((r) => r.value)

    return { dishes, restaurants }
  }

  const sendPrompt = async (text: string) => {
    const trimmed = text.trim()
    if (!trimmed || sending) return

    setError(null)
    setLastFailedPrompt(null)
    setInput('')

    const optimisticId = `local-${Date.now()}`
    setMessages((prev) => [
      ...prev,
      {
        id: optimisticId,
        role: 'USER',
        content: trimmed,
        createdAt: new Date().toISOString(),
      },
    ])

    setSending(true)
    try {
      const res = await chatApi.sendMessage({
        conversationId: activeConversationId,
        message: trimmed,
        userConfirmed: false,
        highValueConfirmed: false,
      })

      setActiveConversationId(res.conversationId)

      // Live CartContext synchronization directly from backend response
      if (res.currentCart) {
        setCart(res.currentCart)
      }

      const { dishes, restaurants } = await hydrateMentionedEntities(res.reply)
      const altIds = new Set((res.alternatives ?? []).map((a) => a.dishId))
      const uniqueDishes = dishes.filter((d) => !altIds.has(d.id))

      setMessages((prev) => [
        ...prev,
        {
          id: `assistant-${Date.now()}`,
          role: 'ASSISTANT',
          content: res.reply,
          createdAt: new Date().toISOString(),
          toolTrace: res.toolTrace,
          promptInjectionDetected: res.promptInjectionDetected,
          degraded: res.degraded,
          alternatives: res.alternatives,
          dishes: uniqueDishes,
          restaurants,
          pendingPreview: res.pendingPreview,
        },
      ])

      void loadSidebarData()
    } catch (err) {
      const parsed = parseApiError(err)
      setError(parsed.message)
      setLastFailedPrompt(trimmed)
    } finally {
      setSending(false)
    }
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    void sendPrompt(input)
  }

  const handleAddDishFromChat = async (dishId: string, dishName: string) => {
    try {
      await addItem(dishId, 1)
      showToast('ok', `Added ${dishName} to your live cart.`)
    } catch (err) {
      showToast('err', parseApiError(err).message)
    }
  }

  const handleOrderPlacedFromChat = async (order: OrderView) => {
    celebrateOrderPlaced(order.orderNumber)
    await refreshCart()
    setMessages((prev) => [
      ...prev,
      {
        id: `order-confirmed-${order.id}`,
        role: 'ASSISTANT',
        content: `Your order **${order.orderNumber}** from **${order.restaurantName}** has been placed (**${order.status}**). Estimated delivery time: ~${order.estimatedMinutes} minutes.`,
        createdAt: new Date().toISOString(),
      },
    ])
    showToast('ok', `Order ${order.orderNumber} placed!`, order.id)
    void loadSidebarData()
  }

  return (
    <div className="flex min-h-0 flex-1 overflow-hidden bg-cream">
      {/* Sidebar */}
      <ChatSidebar
        conversations={conversations}
        toolLogs={toolLogs}
        activeConversationId={activeConversationId}
        loadingHistory={loadingHistory}
        loadingLogs={loadingLogs}
        onSelectConversation={(id) => void selectConversation(id)}
        onNewChat={startNewChat}
        onRefresh={() => void loadSidebarData()}
        mobileOpen={sidebarOpen}
        onCloseMobile={() => setSidebarOpen(false)}
      />

      {/* Main Chat Workspace */}
      <section className="flex min-w-0 flex-1 flex-col">
        {/* Workspace Header */}
        <header className="flex items-center justify-between gap-3 border-b border-border-warm bg-surface px-4 py-3 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setSidebarOpen(true)}
              className="rounded-xl border border-border-warm bg-cream p-2 text-charcoal lg:hidden"
              aria-label="Open conversations sidebar"
            >
              <Menu className="h-4.5 w-4.5" aria-hidden="true" />
            </button>
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-orange-primary to-amber-accent text-white shadow-xs">
              <Sparkles className="h-4.5 w-4.5" aria-hidden="true" />
            </div>
            <div>
              <h1 className="font-display text-base font-extrabold text-charcoal">
                Genie AI Assistant
              </h1>
              <p className="flex items-center gap-1.5 text-[11px] font-medium text-muted">
                <ShieldCheck className="h-3.5 w-3.5 text-sage" aria-hidden="true" />
                {profile
                  ? `${formatDietLabel(profile.diet)} guard${
                      profile.allergens.length > 0
                        ? ` · Avoiding ${profile.allergens.join(', ')}`
                        : ''
                    }`
                  : 'Connected to 8 MCP tools & backend safeguards'}
              </p>
            </div>
          </div>

          <Link
            to="/cart"
            className="inline-flex items-center gap-2 rounded-xl border border-border-warm bg-cream px-3 py-1.5 text-xs font-bold text-charcoal transition hover:border-orange-primary/40 hover:bg-orange-soft"
          >
            <ShoppingBag className="h-4 w-4 text-orange-primary" aria-hidden="true" />
            <span>
              {itemCount} {itemCount === 1 ? 'item' : 'items'}
            </span>
            {cart && cart.totalAmount > 0 && (
              <span className="text-orange-primary">· {formatINR(cart.totalAmount)}</span>
            )}
          </Link>
        </header>

        {/* Inline Toast */}
        {toast && (
          <div
            role={toast.type === 'err' ? 'alert' : 'status'}
            className={`mx-4 mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border px-3.5 py-2 text-xs font-semibold sm:mx-6 ${
              toast.type === 'ok'
                ? 'border-green-200 bg-sage-soft text-sage'
                : 'border-red-200 bg-crimson-soft text-crimson'
            }`}
          >
            <span className="flex items-center gap-1.5">
              {toast.type === 'ok' ? (
                <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden="true" />
              ) : (
                <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
              )}
              {toast.text}
            </span>
            {toast.orderId && (
              <button
                type="button"
                onClick={() => navigate(`/orders/${encodeURIComponent(toast.orderId!)}`)}
                className="font-bold underline"
              >
                Track order
              </button>
            )}
          </div>
        )}

        {/* Messages Stream */}
        <div className="flex-1 overflow-y-auto px-4 py-5 sm:px-6">
          {loadingThread ? (
            <div className="flex h-full items-center justify-center gap-2 text-sm text-muted">
              <Loader2 className="h-5 w-5 animate-spin text-orange-primary" aria-hidden="true" />
              Loading conversation...
            </div>
          ) : messages.length === 0 ? (
            <div className="mx-auto flex max-w-2xl flex-col items-center justify-center py-10 text-center">
              <div className="flex h-16 w-16 items-center justify-center rounded-3xl bg-gradient-to-br from-orange-primary to-amber-accent text-white shadow-md">
                <Sparkles className="h-8 w-8" aria-hidden="true" />
              </div>
              <h2 className="font-display mt-5 text-2xl font-extrabold text-charcoal sm:text-3xl">
                What are you craving today?
              </h2>
              <p className="mt-2 max-w-lg text-sm leading-relaxed text-muted">
                Ask in plain English to discover restaurants, check allergen safety,
                build your live cart, preview orders, or track deliveries—powered by
                our backend Gemini orchestrator and 8 authenticated MCP tools.
              </p>

              <div className="mt-6 flex justify-center">
                <SuggestedPrompts
                  diet={profile?.diet}
                  city={profile?.city}
                  budget={profile?.defaultBudget}
                  onSelect={(prompt) => void sendPrompt(prompt)}
                />
              </div>
            </div>
          ) : (
            <div className="mx-auto max-w-4xl space-y-5">
              {messages.map((msg) => (
                <div key={msg.id} className="space-y-3">
                  <MessageBubble
                    role={msg.role}
                    content={msg.content}
                    toolTrace={msg.toolTrace}
                    promptInjectionDetected={msg.promptInjectionDetected}
                    degraded={msg.degraded}
                    createdAt={msg.createdAt}
                  />

                  {msg.role === 'ASSISTANT' && (
                    <ChatDishCards
                      alternatives={msg.alternatives}
                      dishes={msg.dishes}
                      restaurants={msg.restaurants}
                      onAddToCart={handleAddDishFromChat}
                    />
                  )}

                  {msg.role === 'ASSISTANT' && msg.pendingPreview && (
                    <ChatOrderConfirm
                      preview={msg.pendingPreview}
                      onOrderPlaced={(o) => void handleOrderPlacedFromChat(o)}
                      onRequestRefreshPreview={() => void sendPrompt('Please refresh my order preview.')}
                    />
                  )}
                </div>
              ))}

              {/* Typing Indicator */}
              {sending && (
                <div className="flex items-center gap-2.5" aria-live="polite">
                  <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-gradient-to-br from-orange-primary to-amber-accent text-white shadow-xs">
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                  </span>
                  <div className="rounded-2xl rounded-tl-sm border border-border-warm bg-surface px-4 py-3 text-xs font-medium text-muted shadow-xs">
                    Genie is thinking &amp; checking safety tools...
                  </div>
                </div>
              )}

              <div ref={scrollEndRef} />
            </div>
          )}
        </div>

        {/* Error & Retry Bar */}
        {error && (
          <div
            role="alert"
            className="mx-4 mb-2 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-red-200 bg-crimson-soft px-4 py-2.5 text-xs font-semibold text-crimson sm:mx-6"
          >
            <span className="flex items-center gap-2">
              <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
              {error}
            </span>
            {lastFailedPrompt && (
              <button
                type="button"
                onClick={() => void sendPrompt(lastFailedPrompt)}
                className="inline-flex items-center gap-1 rounded-lg bg-white px-2.5 py-1 text-crimson shadow-xs hover:bg-cream"
              >
                <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                Retry
              </button>
            )}
          </div>
        )}

        {/* Composer */}
        <footer className="border-t border-border-warm bg-surface px-4 py-3 sm:px-6">
          <form onSubmit={handleSubmit} className="mx-auto flex max-w-4xl items-end gap-2.5">
            <label htmlFor="genie-input" className="sr-only">
              Ask Twiggy Genie
            </label>
            <textarea
              id="genie-input"
              rows={1}
              placeholder="Ask Genie: e.g. 'Find a safe veg dinner under ₹350' or 'Preview my order'..."
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault()
                  void sendPrompt(input)
                }
              }}
              disabled={sending}
              className="input-warm max-h-32 flex-1 resize-none py-2.5 text-sm"
            />
            <button
              type="submit"
              disabled={sending || input.trim().length === 0}
              className="btn-primary shrink-0 px-4 py-2.5 text-sm"
              aria-label="Send message"
            >
              {sending ? (
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              ) : (
                <Send className="h-4 w-4" aria-hidden="true" />
              )}
              <span className="hidden sm:inline">Send</span>
            </button>
          </form>
          <p className="mx-auto mt-1.5 max-w-4xl text-center text-[10px] text-muted">
            Genie never places orders without your explicit confirmation. Orders above
            ₹2,000 require extra confirmation.
          </p>
        </footer>
      </section>
    </div>
  )
}
