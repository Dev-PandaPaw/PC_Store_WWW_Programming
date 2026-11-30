import type { ChatAttachment } from '../components/ChatAttachmentInput'
import type { AdvisorResponse, HardwareContext } from '../services/aiAdvisor'

export interface AdvisorTurn {
  id: number
  question: string
  answer?: AdvisorResponse
  error?: string
  code?: string
  hardware?: HardwareContext
  attachment?: ChatAttachment
  attachmentName?: string
}

export interface AdvisorConversation {
  id: string
  turns: AdvisorTurn[]
  hardware?: HardwareContext
}

interface AdvisorHistory {
  conversationId: string
  conversations: AdvisorConversation[]
}

export function advisorHistoryKey(userId?: string) {
  return `pc_ai_history_v1:${userId ? `account:${encodeURIComponent(userId)}` : 'guest'}:`
}

export function newAdvisorConversation(): AdvisorConversation {
  return { id: `${Date.now()}-${crypto.getRandomValues(new Uint32Array(2)).join('-')}`, turns: [] }
}

function readConversation(raw: string | null, id: string): AdvisorConversation | undefined {
  try {
    const conversation = JSON.parse(raw ?? 'null') as AdvisorConversation | null
    if (conversation?.id !== id || !Array.isArray(conversation.turns)) return
    const turns = conversation.turns
      .filter(turn => Number.isSafeInteger(turn?.id) && typeof turn.question === 'string')
      .map(turn => ({
        ...turn,
        error: turn.error || (turn.answer ? undefined : 'Câu trả lời bị gián đoạn. Bạn có thể gửi lại tin nhắn.'),
      }))
    if (turns.length) return { ...conversation, turns }
  } catch { /* Ignore an unreadable conversation. */ }
}

export function loadAdvisorHistory(key: string, storage?: Storage): AdvisorHistory {
  const conversations: AdvisorConversation[] = []
  let activeId: string | null = null
  try {
    storage ??= window.localStorage
    activeId = storage.getItem(`${key}active`)
    for (let index = 0; index < storage.length; index++) {
      const entry = storage.key(index)
      if (!entry?.startsWith(`${key}conversation:`)) continue
      const id = entry.slice(`${key}conversation:`.length)
      const conversation = readConversation(storage.getItem(entry), id)
      if (conversation) conversations.push(conversation)
    }
    conversations.sort((left, right) => right.id.localeCompare(left.id))
  } catch { /* The advisor remains available when browser storage is blocked. */ }

  const active = conversations.find(conversation => conversation.id === activeId)
  if (active) return { conversationId: active.id, conversations }
  const empty = newAdvisorConversation()
  return { conversationId: empty.id, conversations: [empty, ...conversations] }
}

export function saveAdvisorHistory(key: string, history: AdvisorHistory, previous: AdvisorHistory, storage?: Storage) {
  try {
    storage ??= window.localStorage
    for (const conversation of history.conversations) {
      if (!conversation.turns.length || previous.conversations.includes(conversation)) continue
      const { id, hardware, turns } = conversation
      const savedTurns = turns.map(({ id, question, hardware, answer, error, code, attachmentName }) => ({
        id, question, hardware, answer, error, code, attachmentName,
      }))
      storage.setItem(`${key}conversation:${id}`, JSON.stringify({ id, hardware, turns: savedTurns }))
    }
    storage.setItem(`${key}active`, history.conversationId)
    return true
  } catch {
    return false
  }
}
