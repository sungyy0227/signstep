import { DurableObject } from "cloudflare:workers";
import type { Receipt } from "./errors";
export interface Reservation {
  sub: string;
  attemptId: string;
  payloadHash: string;
  now?: number;
}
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
      CREATE TABLE IF NOT EXISTS daily (day INTEGER NOT NULL, subject TEXT NOT NULL, count INTEGER NOT NULL, PRIMARY KEY(day,subject));`);
  }
  async reserve(r: Reservation) {
    const now = r.now ?? Date.now();
    const day = Math.floor(now / 86400000);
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
          retryAfter: Math.ceil(((day + 1) * 86400000 - now) / 1000),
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
  async alarm() {
    const now = Date.now();
    const sql = this.ctx.storage.sql;
    sql.exec("DELETE FROM attempts WHERE expires <= ?", now);
    sql.exec("DELETE FROM daily WHERE day < ?", Math.floor(now / 86400000));
    const next = sql
      .exec<{
        expiry: number | null;
      }>("SELECT MIN(expires) AS expiry FROM attempts")
      .one().expiry;
    if (next !== null)
      await this.ctx.storage.setAlarm(Math.min(next, now + 3600000));
  }
}
