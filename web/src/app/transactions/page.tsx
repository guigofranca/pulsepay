"use client";

import { useCallback, useEffect, useState } from "react";
import { TransactionApi, errorMessage } from "@/lib/api";
import {
  formatDate,
  formatMoney,
  isCredit,
  transactionLabel,
} from "@/lib/format";
import type { PageResponse, TransactionResponse } from "@/lib/types";
import { RequireAuth } from "@/components/RequireAuth";
import { Alert, Button, Card } from "@/components/ui";

const PAGE_SIZE = 10;

function StatusBadge({ status }: { status: TransactionResponse["status"] }) {
  const styles: Record<string, string> = {
    COMPLETED: "bg-emerald-50 text-emerald-700",
    PENDING: "bg-amber-50 text-amber-700",
    FAILED: "bg-rose-50 text-rose-700",
  };
  return (
    <span
      className={`inline-block rounded-full px-2 py-0.5 text-xs font-medium ${styles[status] ?? "bg-slate-100 text-slate-600"}`}
    >
      {status.toLowerCase()}
    </span>
  );
}

function TransactionsContent() {
  const [data, setData] = useState<PageResponse<TransactionResponse> | null>(null);
  const [page, setPage] = useState(0);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const load = useCallback(async (p: number) => {
    setLoading(true);
    setError("");
    try {
      setData(await TransactionApi.history(p, PAGE_SIZE));
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load(page);
  }, [page, load]);

  const rows = data?.content ?? [];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Transactions</h1>
        <p className="text-sm text-slate-500">Your full account history.</p>
      </div>

      <Alert message={error} />

      <Card className="p-0">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500">
              <tr>
                <th className="px-6 py-3 font-medium">Type</th>
                <th className="px-6 py-3 font-medium">Counterparty</th>
                <th className="px-6 py-3 font-medium">Date</th>
                <th className="px-6 py-3 font-medium">Status</th>
                <th className="px-6 py-3 text-right font-medium">Amount</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {rows.length === 0 && !loading && (
                <tr>
                  <td colSpan={5} className="px-6 py-12 text-center text-slate-400">
                    No transactions yet.
                  </td>
                </tr>
              )}
              {rows.map((tx) => {
                const credit = isCredit(tx.type);
                return (
                  <tr key={tx.id} className="hover:bg-slate-50">
                    <td className="px-6 py-4">
                      <div className="font-medium text-slate-900">
                        {transactionLabel(tx.type)}
                      </div>
                      {tx.description && (
                        <div className="text-xs text-slate-400">{tx.description}</div>
                      )}
                    </td>
                    <td className="px-6 py-4 font-mono text-xs text-slate-500">
                      {tx.counterpartyAccountNumber ?? "—"}
                    </td>
                    <td className="px-6 py-4 text-slate-500">
                      {formatDate(tx.createdAt)}
                    </td>
                    <td className="px-6 py-4">
                      <StatusBadge status={tx.status} />
                    </td>
                    <td
                      className={`px-6 py-4 text-right font-semibold ${
                        credit ? "text-emerald-600" : "text-slate-900"
                      }`}
                    >
                      {credit ? "+" : "−"}
                      {formatMoney(tx.amount)}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </Card>

      <div className="flex items-center justify-between">
        <p className="text-sm text-slate-500">
          {data
            ? `Page ${data.page + 1} of ${Math.max(data.totalPages, 1)} · ${data.totalElements} total`
            : ""}
        </p>
        <div className="flex gap-2">
          <Button
            variant="secondary"
            disabled={loading || page === 0}
            onClick={() => setPage((p) => Math.max(p - 1, 0))}
          >
            Previous
          </Button>
          <Button
            variant="secondary"
            disabled={loading || (data?.last ?? true)}
            onClick={() => setPage((p) => p + 1)}
          >
            Next
          </Button>
        </div>
      </div>
    </div>
  );
}

export default function TransactionsPage() {
  return (
    <RequireAuth>
      <TransactionsContent />
    </RequireAuth>
  );
}
