import { DEMO_WATCH_MS, demoComplete } from "./ads";
import { DurableObject } from "cloudflare:workers";
import { kstDay, nextKstMidnight } from "./kst";
import type { Receipt } from "./errors";
export interface Reservation {
  sub: string;
  attemptId: string;
  payloadHash: string;
  now?: number;
}
export interface CreditRequest {
  owner: string;
  route: string;
  request: string;
  holder: string;
  now?: number;
}
type CreditSource = "daily" | "reward-ad" | "reward-demo";
type CreditState = "held" | "committed" | "released" | "expired";
type CreditHold = {
  owner: string;
  route: string;
  request: string;
  holder: string;
  source: CreditSource;
  day: number;
  created: number;
  state: CreditState;
};
const HOLD_TTL = 120000;
type Row = {
  hash: string;
  created: number;
  expires: number;
  receipt: string | null;
};
export class MissionQuota extends DurableObject<unknown> {
  constructor(ctx: DurableObjectState, env: unknown) {
    super(ctx, env);
    ctx.storage.sql
      .exec(`CREATE TABLE IF NOT EXISTS attempts (subject TEXT NOT NULL, attempt TEXT NOT NULL, hash TEXT NOT NULL, created INTEGER NOT NULL, expires INTEGER NOT NULL, receipt TEXT, PRIMARY KEY(subject,attempt));
      CREATE INDEX IF NOT EXISTS attempts_created ON attempts(created);
      CREATE INDEX IF NOT EXISTS attempts_expires ON attempts(expires);
      CREATE TABLE IF NOT EXISTS daily (day INTEGER NOT NULL, subject TEXT NOT NULL, count INTEGER NOT NULL, PRIMARY KEY(day,subject));
      CREATE TABLE IF NOT EXISTS credit_daily (owner TEXT NOT NULL, day INTEGER NOT NULL, used INTEGER NOT NULL CHECK(used >= 0), PRIMARY KEY(owner,day));
      CREATE TABLE IF NOT EXISTS credit_reward (owner TEXT NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('ad','demo')), balance INTEGER NOT NULL CHECK(balance >= 0), PRIMARY KEY(owner,kind));
      CREATE TABLE IF NOT EXISTS credit_holds (owner TEXT NOT NULL, route TEXT NOT NULL, request TEXT NOT NULL, source TEXT NOT NULL, day INTEGER NOT NULL, holder TEXT NOT NULL, created INTEGER NOT NULL, state TEXT NOT NULL, PRIMARY KEY(owner,route,request));
      CREATE INDEX IF NOT EXISTS credit_holds_expiry ON credit_holds(state,created);
      CREATE TABLE IF NOT EXISTS ad_grants (owner TEXT NOT NULL, grant TEXT NOT NULL, kind TEXT NOT NULL, started INTEGER NOT NULL, completed INTEGER, PRIMARY KEY(owner,grant));`);
  }
  async lookup(r: Reservation) {
    const now = r.now ?? Date.now();
    const existing = this.ctx.storage.sql
      .exec<Row>(
        "SELECT hash,created,expires,receipt FROM attempts WHERE subject=? AND attempt=? AND expires>?",
        r.sub,
        r.attemptId,
        now,
      )
      .toArray()[0];
    if (!existing) return { kind: "missing" as const };
    if (existing.hash !== r.payloadHash) return { kind: "conflict" as const };
    if (existing.receipt)
      return {
        kind: "cached" as const,
        receipt: JSON.parse(existing.receipt) as Receipt,
      };
    return {
      kind:
        now - existing.created < 30000
          ? ("inProgress" as const)
          : ("unrecoverable" as const),
    };
  }
  async reserve(r: Reservation) {
    const now = r.now ?? Date.now();
    const day = kstDay(now);
    const sql = this.ctx.storage.sql;
    const result = this.ctx.storage.transactionSync(() => {
      sql.exec("DELETE FROM attempts WHERE expires <= ?", now);
      sql.exec("DELETE FROM daily WHERE day < ?", day);
      const existing = sql
        .exec<Row>(
          "SELECT hash,created,expires,receipt FROM attempts WHERE subject=? AND attempt=?",
          r.sub,
          r.attemptId,
        )
        .toArray()[0];
      if (existing) {
        if (existing.hash !== r.payloadHash) return { kind: "conflict" };
        if (existing.receipt)
          return {
            kind: "cached",
            receipt: JSON.parse(existing.receipt) as Receipt,
          };
        return {
          kind: now - existing.created < 30000 ? "inProgress" : "unrecoverable",
          retryAfter: 2,
        };
      }
      const count = (query: string, ...bindings: (string | number)[]) =>
        Number(sql.exec<{ n: number }>(query, ...bindings).one().n);
      if (
        count(
          "SELECT COUNT(*) AS n FROM attempts WHERE receipt IS NULL AND created > ?",
          now - 30000,
        ) >= 3
      )
        return { kind: "limited", retryAfter: 2 };
      if (
        count(
          "SELECT COUNT(*) AS n FROM attempts WHERE subject=? AND created > ?",
          r.sub,
          now - 60000,
        ) >= 6
      )
        return { kind: "limited", retryAfter: 60 };
      if (
        count(
          "SELECT COALESCE(SUM(count),0) AS n FROM daily WHERE day=? AND subject=?",
          day,
          r.sub,
        ) >= 100 ||
        count(
          "SELECT COALESCE(SUM(count),0) AS n FROM daily WHERE day=? AND subject=?",
          day,
          "*",
        ) >= 500
      )
        return {
          kind: "limited",
          retryAfter: Math.ceil((nextKstMidnight(now) - now) / 1000),
        };
      sql.exec(
        "INSERT INTO attempts(subject,attempt,hash,created,expires) VALUES(?,?,?,?,?)",
        r.sub,
        r.attemptId,
        r.payloadHash,
        now,
        now + 86400000,
      );
      for (const subject of [r.sub, "*"])
        sql.exec(
          "INSERT INTO daily(day,subject,count) VALUES(?,?,1) ON CONFLICT(day,subject) DO UPDATE SET count=count+1",
          day,
          subject,
        );
      return { kind: "reserved" };
    });
    // Schedule once while active. An alarm removes stale receipts even with no new traffic.
    if ((await this.ctx.storage.getAlarm()) === null)
      await this.ctx.storage.setAlarm(Date.now() + 3600000);
    return result;
  }
  async complete(r: Reservation, receipt: Receipt) {
    this.ctx.storage.sql.exec(
      "UPDATE attempts SET receipt=? WHERE subject=? AND attempt=? AND hash=? AND receipt IS NULL",
      JSON.stringify(receipt),
      r.sub,
      r.attemptId,
      r.payloadHash,
    );
  }
  private creditHold(r: CreditRequest) {
    return this.ctx.storage.sql
      .exec<CreditHold>(
        "SELECT * FROM credit_holds WHERE owner=? AND route=? AND request=?",
        r.owner,
        r.route,
        r.request,
      )
      .toArray()[0];
  }
  private expireCredits(now: number) {
    const sql = this.ctx.storage.sql;
    const expired = sql
      .exec<CreditHold>(
        "SELECT * FROM credit_holds WHERE state='held' AND created<=?",
        now - HOLD_TTL,
      )
      .toArray();
    for (const h of expired) {
      if (h.source === "daily")
        sql.exec(
          "UPDATE credit_daily SET used=used-1 WHERE owner=? AND day=?",
          h.owner,
          h.day,
        );
      sql.exec(
        "UPDATE credit_holds SET state='expired' WHERE owner=? AND route=? AND request=? AND state='held'",
        h.owner,
        h.route,
        h.request,
      );
    }
  }
  private creditBalance(owner: string, now: number) {
    const sql = this.ctx.storage.sql;
    const used =
      sql
        .exec<{
          used: number;
        }>(
          "SELECT used FROM credit_daily WHERE owner=? AND day=?",
          owner,
          kstDay(now),
        )
        .toArray()[0]?.used ?? 0;
    const available = (kind: "ad" | "demo") => {
      const balance =
        sql
          .exec<{
            balance: number;
          }>(
            "SELECT balance FROM credit_reward WHERE owner=? AND kind=?",
            owner,
            kind,
          )
          .toArray()[0]?.balance ?? 0;
      const held = sql
        .exec<{
          n: number;
        }>(
          "SELECT COUNT(*) AS n FROM credit_holds WHERE owner=? AND source=? AND state='held'",
          owner,
          `reward-${kind}`,
        )
        .one().n;
      return balance - held;
    };
    return {
      dailyFreeRemaining: 3 - used,
      dailyFreeLimit: 3 as const,
      reward: { ad: available("ad"), demo: available("demo") },
      resetsAt: nextKstMidnight(now),
    };
  }
  async balance(owner: string, now = Date.now()) {
    return this.ctx.storage.transactionSync(() => {
      this.expireCredits(now);
      return this.creditBalance(owner, now);
    });
  }
  private async scheduleCredits() {
    // At most two minutes to the next expiry sweep, including after an idle restart.
    const wake = Date.now() + HOLD_TTL;
    const current = await this.ctx.storage.getAlarm();
    if (current === null || current > wake)
      await this.ctx.storage.setAlarm(wake);
  }
  async hold(r: CreditRequest & { demoEnabled: boolean }) {
    const now = r.now ?? Date.now();
    const result = this.ctx.storage.transactionSync(() => {
      this.expireCredits(now);
      const old = this.creditHold(r);
      if (old?.state === "committed")
        return { kind: "alreadyCommitted" as const };
      if (old?.state === "held")
        return old.holder === r.holder
          ? { kind: "held" as const, source: old.source, day: old.day }
          : { kind: "heldByOther" as const };
      // A fresh holder is required when reusing a released/expired request.
      if (old?.holder === r.holder) return { kind: "heldByOther" as const };
      const balance = this.creditBalance(r.owner, now);
      const source: CreditSource | null =
        balance.dailyFreeRemaining > 0
          ? "daily"
          : balance.reward.ad > 0
            ? "reward-ad"
            : r.demoEnabled && balance.reward.demo > 0
              ? "reward-demo"
              : null;
      if (!source) return { kind: "exhausted" as const, balance };
      const day = kstDay(now);
      const sql = this.ctx.storage.sql;
      if (source === "daily")
        sql.exec(
          "INSERT INTO credit_daily(owner,day,used) VALUES(?,?,1) ON CONFLICT(owner,day) DO UPDATE SET used=used+1",
          r.owner,
          day,
        );
      sql.exec(
        "INSERT INTO credit_holds(owner,route,request,source,day,holder,created,state) VALUES(?,?,?,?,?,?,?,'held') ON CONFLICT(owner,route,request) DO UPDATE SET source=excluded.source,day=excluded.day,holder=excluded.holder,created=excluded.created,state='held'",
        r.owner,
        r.route,
        r.request,
        source,
        day,
        r.holder,
        now,
      );
      return { kind: "held" as const, source, day };
    });
    await this.scheduleCredits();
    return result;
  }
  private transitionCredit(r: CreditRequest, target: "committed" | "released") {
    return this.ctx.storage.transactionSync(() => {
      this.expireCredits(r.now ?? Date.now());
      const h = this.creditHold(r);
      if (!h) return { state: "missing" as const };
      if (h.state !== "held" || h.holder !== r.holder)
        return { state: h.state };
      const sql = this.ctx.storage.sql;
      if (target === "released" && h.source === "daily")
        sql.exec(
          "UPDATE credit_daily SET used=used-1 WHERE owner=? AND day=?",
          h.owner,
          h.day,
        );
      if (target === "committed" && h.source !== "daily")
        sql.exec(
          "UPDATE credit_reward SET balance=balance-1 WHERE owner=? AND kind=?",
          h.owner,
          h.source === "reward-ad" ? "ad" : "demo",
        );
      sql.exec(
        "UPDATE credit_holds SET state=? WHERE owner=? AND route=? AND request=? AND state='held' AND holder=?",
        target,
        r.owner,
        r.route,
        r.request,
        r.holder,
      );
      return { state: target };
    });
  }
  async commit(r: CreditRequest) {
    return this.transitionCredit(r, "committed");
  }
  async release(r: CreditRequest) {
    return this.transitionCredit(r, "released");
  }
  async grantReward(owner: string, kind: "ad" | "demo", grantId: string) {
    const result = this.ctx.storage.transactionSync(() => {
      const sql = this.ctx.storage.sql;
      const prior = sql
        .exec<{
          completed: number | null;
        }>(
          "SELECT completed FROM ad_grants WHERE owner=? AND grant=?",
          owner,
          grantId,
        )
        .toArray()[0];
      if (prior?.completed != null) return { granted: false };
      sql.exec(
        "INSERT INTO ad_grants(owner,grant,kind,started,completed) VALUES(?,?,?,?,?) ON CONFLICT(owner,grant) DO UPDATE SET completed=excluded.completed,kind=excluded.kind",
        owner,
        grantId,
        kind,
        Date.now(),
        Date.now(),
      );
      sql.exec(
        "INSERT INTO credit_reward(owner,kind,balance) VALUES(?,?,1) ON CONFLICT(owner,kind) DO UPDATE SET balance=balance+1",
        owner,
        kind,
      );
      return { granted: true };
    });
    await this.scheduleCredits();
    return result;
  }
  async startDemoAd(owner: string) {
    const grantId = crypto.randomUUID(),
      now = Date.now();
    this.ctx.storage.transactionSync(() => {
      const sql = this.ctx.storage.sql;
      sql.exec(
        "INSERT INTO ad_grants(owner,grant,kind,started,completed) VALUES(?,?,'demo',?,NULL)",
        owner,
        grantId,
        now,
      );
      sql.exec(
        "DELETE FROM ad_grants WHERE owner=? AND completed IS NULL AND grant NOT IN (SELECT grant FROM ad_grants WHERE owner=? AND completed IS NULL ORDER BY started DESC,rowid DESC LIMIT 5)",
        owner,
        owner,
      );
    });
    return { grantId, minWatchSeconds: DEMO_WATCH_MS / 1000, demo: true };
  }
  async completeDemoAd(owner: string, grantId: string) {
    const grant = this.ctx.storage.sql
      .exec<{
        started: number;
        completed: number | null;
        kind: string;
      }>("SELECT started,completed,kind FROM ad_grants WHERE owner=? AND grant=?", owner, grantId)
      .toArray()[0];
    if (!grant || grant.kind !== "demo") return { kind: "missing" as const };
    if (grant.completed === null && !demoComplete(grant.started, Date.now()))
      return { kind: "tooEarly" as const };
    // grantReward mutates synchronously in a transaction before its first await.
    await this.grantReward(owner, "demo", grantId);
    return { kind: "completed" as const, grantId, reward: 1, demo: true };
  }
  async alarm() {
    const now = Date.now();
    const sql = this.ctx.storage.sql;
    sql.exec("DELETE FROM attempts WHERE expires <= ?", now);
    sql.exec("DELETE FROM daily WHERE day < ?", kstDay(now));
    this.ctx.storage.transactionSync(() => {
      this.expireCredits(now);
      sql.exec("DELETE FROM credit_daily WHERE day < ?", kstDay(now) - 8);
    });
    const next = sql
      .exec<{
        expiry: number | null;
      }>("SELECT MIN(expires) AS expiry FROM attempts")
      .one().expiry;
    const holdExpiry = sql
      .exec<{
        expiry: number | null;
      }>(
        "SELECT MIN(created)+120000 AS expiry FROM credit_holds WHERE state='held'",
      )
      .one().expiry;
    const hasDaily =
      sql.exec<{ n: number }>("SELECT COUNT(*) AS n FROM credit_daily").one()
        .n > 0;
    const deadlines = [
      next,
      holdExpiry,
      hasDaily ? now + 3600000 : null,
    ].filter((v): v is number => v !== null);
    if (deadlines.length)
      await this.ctx.storage.setAlarm(
        Math.max(now + 1, Math.min(...deadlines, now + 3600000)),
      );
  }
}
