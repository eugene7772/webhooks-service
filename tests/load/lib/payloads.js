export function genericPayload(eventId, aggregateId = 'user-123') {
  return JSON.stringify({
    externalEventId: eventId,
    eventType: 'test.created',
    occurredAt: new Date().toISOString(),
    aggregateId,
    payload: {
      message: 'hello from k6',
    },
  });
}

export function telegramPayload(updateId, chatId = 123456789) {
  return JSON.stringify({
    update_id: updateId,
    message: {
      message_id: updateId % 100000,
      date: Math.floor(Date.now() / 1000),
      chat: {
        id: chatId,
        type: 'private',
      },
      text: 'hello from k6 telegram baseline',
    },
  });
}
