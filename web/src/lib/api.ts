import axios, { AxiosError } from "axios";
import type {
  AccountResponse,
  ApiError,
  AuthResponse,
  LoginPayload,
  PageResponse,
  RegisterPayload,
  TransactionResponse,
} from "./types";

const TOKEN_KEY = "pulsepay_token";

export const api = axios.create({
  baseURL: process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080",
  headers: { "Content-Type": "application/json" },
});

// --- Token storage (localStorage) ---
export function getToken(): string | null {
  if (typeof window === "undefined") return null;
  return window.localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string): void {
  window.localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken(): void {
  window.localStorage.removeItem(TOKEN_KEY);
}

// Attach the JWT to every request when present.
api.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

/** Extracts a human-readable message from an axios error. */
export function errorMessage(err: unknown): string {
  const axiosErr = err as AxiosError<ApiError>;
  const data = axiosErr.response?.data;
  if (data?.fieldErrors?.length) {
    return data.fieldErrors.map((f) => `${f.field}: ${f.message}`).join(", ");
  }
  if (data?.message) return data.message;
  if (axiosErr.message) return axiosErr.message;
  return "Something went wrong. Please try again.";
}

/** Generates a random Idempotency-Key for a mutating request. */
export function newIdempotencyKey(): string {
  if (typeof crypto !== "undefined" && "randomUUID" in crypto) {
    return crypto.randomUUID();
  }
  return `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

// --- API calls ---
export const AuthApi = {
  register: (payload: RegisterPayload) =>
    api.post<AuthResponse>("/auth/register", payload).then((r) => r.data),
  login: (payload: LoginPayload) =>
    api.post<AuthResponse>("/auth/login", payload).then((r) => r.data),
};

export const AccountApi = {
  me: () => api.get<AccountResponse>("/accounts/me").then((r) => r.data),
};

interface AmountPayload {
  amount: string;
  description?: string;
}

interface TransferPayload {
  recipientAccountNumber: string;
  amount: string;
  description?: string;
}

export const TransactionApi = {
  deposit: (payload: AmountPayload) =>
    api
      .post<TransactionResponse>("/transactions/deposit", payload, {
        headers: { "Idempotency-Key": newIdempotencyKey() },
      })
      .then((r) => r.data),
  withdraw: (payload: AmountPayload) =>
    api
      .post<TransactionResponse>("/transactions/withdraw", payload, {
        headers: { "Idempotency-Key": newIdempotencyKey() },
      })
      .then((r) => r.data),
  transfer: (payload: TransferPayload, idempotencyKey: string) =>
    api
      .post<TransactionResponse>("/transactions/transfer", payload, {
        headers: { "Idempotency-Key": idempotencyKey },
      })
      .then((r) => r.data),
  history: (page: number, size: number) =>
    api
      .get<PageResponse<TransactionResponse>>("/transactions", {
        params: { page, size },
      })
      .then((r) => r.data),
};
