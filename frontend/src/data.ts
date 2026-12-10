import { useEffect, useState } from "react";

export interface Profile {
  id: string;
  email: string;
  displayName: string | null;
  role: string;
}
export interface Gear {
  id: number;
  name: string;
  category: string;
  weightGrams: number;
  minTemperatureC: number;
  rentalPrice: number;
  season: string;
  waterproofRating: string;
  volumeLiters: number;
  wearPercent: number;
  availableQuantity?: number;
  reservedQuantity?: number;
}
export interface Ward {
  id: number;
  gearItemId: number;
  name: string;
}
export interface Trip {
  id: string;
  name: string;
  destination: string;
  season: string;
  minTemperatureC: number;
  maxWeightGrams: number;
  budget: number;
  status: string;
  favorite: boolean;
}
export interface Detail extends Trip {
  totalWeightGrams: number;
  loadout: {
    id: string;
    gearItemId: number;
    name: string;
    minTemperatureC: number;
    category: string;
    weightGrams: number;
    rentalPrice: number;
    quantity: number;
    source: string;
  }[];
}
export interface Order {
  status: string;
  totalAmount: number;
  rejectionReason: string | null;
  lines: {
    id: string;
    gearItemId: number;
    gearName: string;
    quantity: number;
    lineTotal: number;
  }[];
}
export interface Page<T> {
  content: T[];
  page: { number: number; size: number; totalElements: number };
}
export const seasons = {
  WINTER: "Зима",
  SUMMER: "Лето",
  EXTREME: "Экстрим",
  ALL_SEASON: "Все сезоны",
};
export const water = {
  NONE: "Нет",
  RESISTANT: "Влагоустойчивое",
  WATERPROOF: "Водонепроницаемое",
};
export const roles = {
  ROLE_HIKER: "Турист",
  ROLE_GUIDE: "Гид",
  ROLE_ADMIN: "Администратор",
};
export const states = {
  DRAFT: "Черновик",
  PENDING_PROVISIONING: "Проверяем аренду",
  READY_FOR_EXPEDITION: "Поход готов",
  PACKING_FAILED: "Сборка не удалась",
  CANCELLED: "Отменён",
  CONFIRMED: "Подтверждён",
  REJECTED: "Отклонён",
};
export const label = (map: Record<string, string>, key: string) =>
  map[key] ?? key;
export const fmt = (value: number) => value.toLocaleString("ru-RU");
export const tokenKey = "nomadpack.access";
export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message);
  }
}
export async function api<T>(
  path: string,
  method = "GET",
  body?: unknown,
): Promise<T> {
  const token = sessionStorage.getItem(tokenKey);
  const headers: Record<string, string> = {
    "X-Correlation-Id": crypto.randomUUID(),
  };
  if (token) headers.Authorization = "Bearer " + token;
  if (body !== undefined) headers["Content-Type"] = "application/json";
  let res: Response;
  try {
    res = await fetch("/api/v1" + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new Error("Не удалось связаться с Gateway. Проверьте подключение.");
  }
  const raw = await res.text();
  let data;
  try {
    data = raw ? JSON.parse(raw) : undefined;
  } catch {
    data = undefined;
  }
  if (!res.ok) {
    if (
      res.status === 401 &&
      token &&
      token === sessionStorage.getItem(tokenKey)
    )
      window.dispatchEvent(new Event("session-expired"));
    const messages: Record<number, string> = {
      400: "Проверьте введённые значения.",
      401: "Проверьте почту и пароль.",
      403: "Недостаточно прав.",
      404: "Запись не найдена.",
      409: "Конфликт данных. Обновите страницу и проверьте значения.",
    };
    throw new ApiError(
      res.status,
      data?.detail ||
        data?.message ||
        messages[res.status] ||
        "Ошибка сервера (" + res.status + ").",
    );
  }
  return data as T;
}
export function useRead<T>(path: string | null, revision = 0) {
  const [result, set] = useState<{ key: string; data?: T; error?: string }>({
    key: "",
  });
  const key = JSON.stringify([path, revision]);
  useEffect(() => {
    let active = true;
    if (path)
      api<T>(path)
        .then((data) => {
          if (active) set({ key, data });
        })
        .catch((e) => {
          if (active) set({ key, error: e.message });
        });
    return () => {
      active = false;
    };
  }, [path, key]);
  return result.key === key ? result : { key };
}
