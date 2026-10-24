// Cross-checks android/test-fixtures/learning-golden.json against the prototype rules.
// Run from the repository root: node --test android/tools/learning-golden.test.cjs
const {test} = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.join(__dirname, '../..');
const L = require(path.join(root, 'src/learning.js'));
const Q = require(path.join(root, 'src/quiz.js'));
const golden = JSON.parse(fs.readFileSync(path.join(__dirname, '../test-fixtures/learning-golden.json'), 'utf8'));
const context = {window: {}};
vm.createContext(context);
vm.runInContext(fs.readFileSync(path.join(root, 'src/content.js'), 'utf8'), context);
const cards = context.window.SignContent.cards;

const toJsRecords = records => Object.fromEntries(Object.entries(records).map(([id, r]) =>
  [id, {level: r.level, nextReviewAt: r.nextReviewAtMs, lastStudiedAt: r.lastStudiedAtMs,
    correctCount: r.correctCount, wrongCount: r.wrongCount, everMissed: r.everMissed}]));
// Same shapes app.js builds for its category, set, review and session-review actions.
const toJsRequest = request => {
  if (request.mode === 'BROWSE') {
    const ids = cards.filter(c => c.category === request.category).slice(request.set * 10, request.set * 10 + 10).map(c => c.id);
    return {mode: 'BROWSE', category: request.category, ids, set: request.set};
  }
  if (request.sessionCardIds) return {mode: 'REVIEW', ids: request.sessionCardIds, scope: 'SESSION_REVIEW'};
  return request.category ? {mode: request.mode, category: request.category} : {mode: request.mode};
};
const project = state => ({
  records: Object.fromEntries(Object.entries(state.records).map(([id, r]) =>
    [id, {level: r.level, nextReviewAtMs: r.nextReviewAt, lastStudiedAtMs: r.lastStudiedAt,
      correctCount: r.correctCount, wrongCount: r.wrongCount, everMissed: r.everMissed}])),
  session: state.session && {
    cardIds: state.session.cardIds, cursor: state.session.cursor, results: state.session.results,
    lifecycle: state.session.state, initialCount: state.session.initialCardCount,
    excluded: state.session.excludedCards.map(entry => entry.id),
  },
  pendingAnswer: state.pendingAnswer,
  history: state.history.map(e => ({cardId: e.cardId, method: e.method, correct: e.correct, atMs: e.at,
    fromLevel: e.fromLevel, toLevel: e.toLevel, previousNextReviewAtMs: e.previousNextReviewAt, nextReviewAtMs: e.nextReviewAt})),
});

test('golden uses the same memory configuration as the prototype', () => {
  assert.deepEqual(golden.memory, {intervalsDays: [...L.MEMORY.intervalsDays].slice(1),
    startOnCorrect: {...L.MEMORY.startOnCorrect}, startOnWrong: L.MEMORY.startOnWrong});
});

test('golden was cross-checked against the current prototype sources', () => {
  for (const [file, hash] of Object.entries(golden.crossCheckedWith)) {
    assert.equal(crypto.createHash('sha256').update(fs.readFileSync(path.join(root, file))).digest('hex'), hash, file);
  }
});

for (const scenario of golden.selection) {
  test(`selection ${scenario.requirement}: ${scenario.name}`, () => {
    assert.deepEqual(L.selectCards(cards, toJsRecords(scenario.records), toJsRequest(scenario.request), scenario.nowMs), scenario.expected);
  });
}

for (const scenario of golden.transitions) {
  test(`transition ${scenario.requirement}: ${scenario.name}`, () => {
    let state = {...L.createState(), records: toJsRecords(scenario.initialRecords)};
    let undo = null;
    for (const step of scenario.steps) {
      const run = {
        start: () => L.startSession(state, cards, toJsRequest(step.request), step.atMs),
        classify: () => { const result = Q.choose(state, step.card, step.status, step.atMs); undo = result.undo; return result.state; },
        acknowledge: () => Q.acknowledge(state),
        undo: () => { const restored = L.undo(undo); undo = null; return restored; },
        skip: () => L.skip(state, step.card),
        reset: () => L.createState(),
      }[step.op];
      assert.ok(run, `unknown op ${step.op}`);
      if (step.rejected) {
        const before = L.copy(state);
        assert.throws(run, `${step.op} must be rejected`);
        assert.deepEqual(state, before);
        continue;
      }
      state = run();
      if (step.expect) assert.deepEqual(project(state), step.expect, `${step.op} ${step.card || ''}`);
    }
  });
}
