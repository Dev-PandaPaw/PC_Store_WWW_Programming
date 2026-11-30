import assert from 'node:assert/strict'
import test from 'node:test'
import { advisorHistoryKey, loadAdvisorHistory, newAdvisorConversation, saveAdvisorHistory } from '../src/utils/advisorHistory.ts'

function memoryStorage() {
  const entries = new Map()
  return {
    get length() { return entries.size },
    key: index => [...entries.keys()][index] ?? null,
    getItem: key => entries.get(key) ?? null,
    setItem: (key, value) => entries.set(key, value),
  }
}

function addTurn(history, turn) {
  return {
    ...history,
    conversations: history.conversations.map(conversation => conversation.id === history.conversationId
      ? { ...conversation, turns: [...conversation.turns, turn] }
      : conversation),
  }
}

test('restores the active conversation and its answer after reopening', () => {
  const storage = memoryStorage()
  const key = advisorHistoryKey('customer-a')
  const before = loadAdvisorHistory(key, storage)
  const answer = { message: 'Cấu hình tham khảo', products: [], suggestions: ['Tìm cấu hình rẻ hơn'] }
  const first = addTurn(before, { id: 1, question: 'Build PC chơi game', answer })
  assert.equal(saveAdvisorHistory(key, first, before, storage), true)
  const empty = newAdvisorConversation()
  const next = { conversationId: empty.id, conversations: [empty, ...first.conversations] }
  const second = addTurn(next, { id: 2, question: 'Tư vấn màn hình', error: 'Tạm thời gián đoạn' })
  assert.equal(saveAdvisorHistory(key, second, first, storage), true)
  assert.equal(saveAdvisorHistory(key, { ...second, conversationId: first.conversationId }, second, storage), true)

  const restored = loadAdvisorHistory(key, storage)
  assert.equal(restored.conversationId, first.conversationId)
  assert.equal(restored.conversations.length, 2)
  assert.deepEqual(restored.conversations.find(item => item.id === first.conversationId).turns[0].answer, answer)
  assert.equal(restored.conversations.find(item => item.id === second.conversationId).turns[0].error, 'Tạm thời gián đoạn')
})

test('keeps account and guest histories isolated and preserves conversations created from another tab', () => {
  const storage = memoryStorage()
  const key = advisorHistoryKey('customer-a')
  const firstTab = loadAdvisorHistory(key, storage)
  const secondTab = loadAdvisorHistory(key, storage)
  const first = addTurn(firstTab, { id: 1, question: 'Cuộc trò chuyện A' })
  const second = addTurn(secondTab, { id: 2, question: 'Cuộc trò chuyện B' })
  saveAdvisorHistory(key, first, firstTab, storage)
  saveAdvisorHistory(key, second, secondTab, storage)

  assert.deepEqual(loadAdvisorHistory(key, storage).conversations.map(item => item.turns[0].id).sort(), [1, 2])
  assert.deepEqual(loadAdvisorHistory(advisorHistoryKey('customer-b'), storage).conversations[0].turns, [])
  assert.deepEqual(loadAdvisorHistory(advisorHistoryKey(), storage).conversations[0].turns, [])
})

test('restores interrupted messages with hardware context and stores only the attachment name', () => {
  const storage = memoryStorage()
  const key = advisorHistoryKey()
  const before = loadAdvisorHistory(key, storage)
  const hardware = { use: 'current', components: [{ category: 'cpu' }], filename: 'specs.txt' }
  const history = addTurn(before, {
    id: 1,
    question: 'Nâng cấp theo cấu hình này',
    hardware,
    attachmentName: 'specs.txt',
    attachment: { file: new File(['file-contents'], 'specs.txt'), use: 'current' },
  })
  history.conversations[0].hardware = hardware
  saveAdvisorHistory(key, history, before, storage)

  const stored = storage.getItem(`${key}conversation:${history.conversationId}`)
  assert.equal(Object.hasOwn(JSON.parse(stored).turns[0], 'attachment'), false)
  const [conversation] = loadAdvisorHistory(key, storage).conversations
  assert.deepEqual(conversation.hardware, hardware)
  assert.deepEqual(conversation.turns[0].hardware, hardware)
  assert.equal(conversation.turns[0].attachmentName, 'specs.txt')
  assert.match(conversation.turns[0].error, /gián đoạn/)
})

test('handles unreadable records and storage failures without blocking chat', () => {
  const storage = memoryStorage()
  const key = advisorHistoryKey()
  storage.setItem(`${key}conversation:corrupted`, '{')
  const before = loadAdvisorHistory(key, storage)
  assert.deepEqual(before.conversations[0].turns, [])
  const after = addTurn(before, { id: 1, question: 'Tư vấn PC' })
  storage.setItem = () => { throw new Error('Quota exceeded') }
  assert.equal(saveAdvisorHistory(key, after, before, storage), false)
})
