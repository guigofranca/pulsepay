"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import { AccountApi, TransactionApi, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { formatMoney } from "@/lib/format";
import type { AccountResponse } from "@/lib/types";
import { RequireAuth } from "@/components/RequireAuth";
import { Alert, Button, Card, Field, Success } from "@/components/ui";

function DashboardContent() {
  const { user } = useAuth();
  const [account, setAccount] = useState<AccountResponse | null>(null);
  const [loadError, setLoadError] = useState("");
  const [mode, setMode] = useState<"deposit" | "withdraw" | null>(null);

  const load = useCallback(async () => {
    try {
      setAccount(await AccountApi.me());
    } catch (err) {
      setLoadError(errorMessage(err));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">
          Hi {user?.fullName?.split(" ")[0] ?? "there"} 👋
        </h1>
        <p className="text-sm text-slate-500">Here&apos;s your wallet overview.</p>
      </div>

      <Alert message={loadError} />

      <Card className="bg-gradient-to-br from-brand-600 to-brand-700 text-white">
        <p className="text-sm font-medium text-brand-100">Available balance</p>
        <p className="mt-2 text-4xl font-bold tracking-tight">
          {account ? formatMoney(account.balance, account.currency) : "—"}
        </p>
        <div className="mt-6 flex items-center justify-between text-sm text-brand-100">
          <span>Account number</span>
          <span className="font-mono font-semibold text-white">
            {account?.accountNumber ?? "—"}
          </span>
        </div>
      </Card>

      <div className="grid gap-3 sm:grid-cols-3">
        <Button onClick={() => setMode("deposit")}>Deposit</Button>
        <Button variant="secondary" onClick={() => setMode("withdraw")}>
          Withdraw
        </Button>
        <Link href="/transfer" className="contents">
          <Button variant="secondary">Send money</Button>
        </Link>
      </div>

      {mode && (
        <AmountForm
          key={mode}
          mode={mode}
          currency={account?.currency ?? "USD"}
          onClose={() => setMode(null)}
          onDone={async () => {
            setMode(null);
            await load();
          }}
        />
      )}
    </div>
  );
}

function AmountForm({
  mode,
  currency,
  onClose,
  onDone,
}: {
  mode: "deposit" | "withdraw";
  currency: string;
  onClose: () => void;
  onDone: () => void | Promise<void>;
}) {
  const [amount, setAmount] = useState("");
  const [description, setDescription] = useState("");
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [submitting, setSubmitting] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError("");
    setSuccess("");
    setSubmitting(true);
    try {
      const payload = { amount, description: description || undefined };
      if (mode === "deposit") {
        await TransactionApi.deposit(payload);
      } else {
        await TransactionApi.withdraw(payload);
      }
      setSuccess(
        `${mode === "deposit" ? "Deposited" : "Withdrew"} ${formatMoney(amount, currency)}.`,
      );
      setTimeout(onDone, 700);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Card>
      <div className="mb-4 flex items-center justify-between">
        <h2 className="text-lg font-semibold capitalize text-slate-900">{mode}</h2>
        <button
          onClick={onClose}
          className="text-sm text-slate-400 hover:text-slate-600"
        >
          Cancel
        </button>
      </div>
      <form onSubmit={onSubmit} className="space-y-4">
        <Alert message={error} />
        <Success message={success} />
        <Field
          label="Amount"
          name="amount"
          type="number"
          step="0.01"
          min="0.01"
          required
          placeholder="0.00"
          value={amount}
          onChange={(e) => setAmount(e.target.value)}
        />
        <Field
          label="Description (optional)"
          name="description"
          type="text"
          maxLength={255}
          value={description}
          onChange={(e) => setDescription(e.target.value)}
        />
        <Button
          type="submit"
          loading={submitting}
          variant={mode === "withdraw" ? "danger" : "primary"}
          className="w-full"
        >
          Confirm {mode}
        </Button>
      </form>
    </Card>
  );
}

export default function DashboardPage() {
  return (
    <RequireAuth>
      <DashboardContent />
    </RequireAuth>
  );
}
