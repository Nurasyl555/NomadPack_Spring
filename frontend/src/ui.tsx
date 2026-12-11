import { useState, type ReactNode } from "react";
import { ChevronLeft, ChevronRight, MountainSnow } from "lucide-react";
import { label, states } from "./data";

export function Brand() {
  return (
    <span className="brand">
      <MountainSnow size={32} />
      Nomad<span>Pack</span>
    </span>
  );
}
export function Header({
  title,
  children,
}: {
  title: string;
  children?: ReactNode;
}) {
  return (
    <header className="page-head">
      <h1>{title}</h1>
      <div className="actions">{children}</div>
    </header>
  );
}
export function Note({ error }: { error?: string }) {
  return error ? (
    <p role="alert" className="error">
      {error}
    </p>
  ) : null;
}
export function Status({ value }: { value: string }) {
  return <span className={"status " + value}>{label(states, value)}</span>;
}
export function Pager({
  page,
  total,
  size,
  onChange,
}: {
  page: number;
  total: number;
  size: number;
  onChange: (n: number) => void;
}) {
  const pages = Math.ceil(total / size);
  return pages > 1 ? (
    <div className="pager">
      <button
        type="button"
        aria-label="Предыдущая страница"
        disabled={!page}
        onClick={() => onChange(page - 1)}
      >
        <ChevronLeft />
      </button>
      {page + 1} / {pages}
      <button
        type="button"
        aria-label="Следующая страница"
        disabled={page + 1 >= pages}
        onClick={() => onChange(page + 1)}
      >
        <ChevronRight />
      </button>
    </div>
  ) : null;
}
export function useAction() {
  const [busy, setBusy] = useState(false),
    [error, setError] = useState("");
  async function run(job: () => Promise<void>) {
    setBusy(true);
    setError("");
    try {
      await job();
    } catch (e) {
      setError(
        e instanceof Error ? e.message : "Не удалось выполнить действие.",
      );
    } finally {
      setBusy(false);
    }
  }
  return { busy, error, run };
}
export type Field = {
  key: string;
  title: string;
  type?: string;
  options?: Record<string, string>;
  min?: number;
  max?: number;
  step?: string;
  value?: string | number;
  maxLength?: number;
};
export function Editor({
  fields,
  submit,
  onSave,
}: {
  fields: Field[];
  submit: string;
  onSave: (values: Record<string, string | number>) => Promise<void>;
}) {
  const action = useAction();
  return (
    <form
      className="editor"
      onSubmit={(e) => {
        e.preventDefault();
        const fd = new FormData(e.currentTarget);
        const values = Object.fromEntries(
          fields.map((f) => [
            f.key,
            f.type === "number" ? Number(fd.get(f.key)) : String(fd.get(f.key)),
          ]),
        );
        void action.run(() => onSave(values));
      }}
    >
      {fields.map((f) => (
        <label key={f.key}>
          {f.title}
          {f.options ? (
            <select name={f.key} defaultValue={f.value}>
              {options(f.options)}
            </select>
          ) : (
            <input
              required
              name={f.key}
              type={f.type || "text"}
              min={f.min}
              max={f.max}
              step={f.step}
              maxLength={f.maxLength}
              defaultValue={f.value}
            />
          )}
        </label>
      ))}
      <Note error={action.error} />
      <button className="primary" disabled={action.busy}>
        {submit}
      </button>
    </form>
  );
}
export const options = (values: Record<string, string>) =>
  Object.entries(values).map(([k, v]) => (
    <option key={k} value={k}>
      {v}
    </option>
  ));
export const categories = {
  TENT: "Палатки",
  SLEEPING_BAG: "Спальники",
  CLOTHING: "Одежда",
  GADGET: "Гаджеты",
  KITCHEN: "Кухня",
  FIRST_AID: "Аптечки",
  BACKPACK: "Рюкзаки",
};
