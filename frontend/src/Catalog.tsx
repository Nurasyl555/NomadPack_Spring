import { useState } from "react";
import { Backpack, Plus } from "lucide-react";
import {
  api,
  fmt,
  label,
  seasons,
  useRead,
  water,
  type Gear,
  type Page,
  type Profile,
  type Ward,
} from "./data";
import {
  categories,
  Editor,
  Header,
  Note,
  options,
  Pager,
  useAction,
  type Field,
} from "./ui";

const fields: Field[] = [
  { key: "name", title: "Название", maxLength: 160 },
  { key: "category", title: "Категория", options: categories },
  { key: "season", title: "Сезон", options: seasons },
  { key: "waterproofRating", title: "Влагозащита", options: water },
  ...(
    [
      ["weightGrams", "Вес, г", 0],
      ["minTemperatureC", "Минимальная температура, °C", -100, 100],
      ["volumeLiters", "Объём, л", 0],
      ["rentalPrice", "Цена аренды", 0],
      ["wearPercent", "Износ, %", 0, 100],
    ] as const
  ).map(([key, title, min, ...max]) => ({
    key,
    title,
    min,
    max: max[0],
    type: "number",
    step: ["volumeLiters", "rentalPrice"].includes(key) ? "0.01" : "1",
  })),
];
export function Catalog({ user }: { user: Profile }) {
  const [filter, setFilter] = useState<Record<string, string>>({}),
    [page, setPage] = useState(0),
    [rev, refresh] = useState(0),
    [edit, setEdit] = useState<Gear | "new" | null>(null);
  const action = useAction(),
    q = new URLSearchParams({ ...filter, page: String(page), size: "12" });
  const list = useRead<Page<Gear>>("/gear?" + q, rev),
    ward = useRead<Ward[]>("/wardrobe", rev);
  const admin = user.role === "ROLE_ADMIN";
  function change(k: string, v: string) {
    const copy = { ...filter };
    if (v) copy[k] = v;
    else delete copy[k];
    setFilter(copy);
    setPage(0);
  }
  return (
    <>
      <Header title="Каталог снаряжения">
        {(admin || user.role === "ROLE_GUIDE") && (
          <button onClick={() => setEdit("new")}>
            <Plus />
            Создать предмет
          </button>
        )}
      </Header>
      {edit && (
        <section className="panel">
          <h2>{edit === "new" ? "Новый предмет" : "Редактировать предмет"}</h2>
          <Editor
            key={edit === "new" ? "new" : edit.id}
            fields={fields.map((f) => ({
              ...f,
              value: edit === "new" ? undefined : edit[f.key as keyof Gear],
            }))}
            submit="Сохранить"
            onSave={async (v) => {
              await api(
                edit === "new" ? "/gear" : "/gear/" + edit.id,
                edit === "new" ? "POST" : "PUT",
                v,
              );
              setEdit(null);
              refresh(rev + 1);
            }}
          />
          <button onClick={() => setEdit(null)}>Отмена</button>
        </section>
      )}
      <section className="panel filters">
        {[
          ["category", "Категория", categories],
          ["season", "Сезон", seasons],
          ["waterproofRating", "Влагозащита", water],
        ].map(([k, title, opts]) => (
          <label key={String(k)}>
            {String(title)}
            <select
              value={filter[String(k)] || ""}
              onChange={(e) => change(String(k), e.target.value)}
            >
              <option value="">Все</option>
              {options(opts as Record<string, string>)}
            </select>
          </label>
        ))}
        {[
          ["maxWeightGrams", "Вес до, г"],
          ["minPrice", "Цена от"],
          ["maxPrice", "Цена до"],
        ].map(([k, t]) => (
          <label key={k}>
            {t}
            <input
              type="number"
              min="0"
              value={filter[k] || ""}
              onChange={(e) => change(k, e.target.value)}
            />
          </label>
        ))}
        <button
          onClick={() => {
            setFilter({});
            setPage(0);
          }}
        >
          Сбросить
        </button>
      </section>
      <Note error={action.error || list.error || ward.error} />
      {!list.data && !list.error && <p>Загружаем каталог…</p>}
      {list.data && (
        <>
          <p className="muted">
            Найдено предметов: {list.data.page.totalElements}
          </p>
          <div className="cards">
            {list.data.content.map((g) => (
              <article className="panel" key={g.id}>
                <small>{label(categories, g.category)}</small>
                <h2>{g.name}</h2>
                <p>
                  {fmt(g.weightGrams)} г · {g.minTemperatureC} °C ·{" "}
                  {label(seasons, g.season)}
                </p>
                <p>
                  {label(water, g.waterproofRating)} · {fmt(g.volumeLiters)} л ·
                  износ {g.wearPercent}%
                </p>
                <p>
                  Цена аренды <b>{fmt(g.rentalPrice)}</b>
                </p>
                <p>
                  Свободно: {g.availableQuantity ?? "Нет данных"} · В резерве:{" "}
                  {g.reservedQuantity ?? "Нет данных"}
                </p>
                <div className="actions">
                  <button
                    disabled={
                      action.busy ||
                      !ward.data ||
                      ward.data.some((w) => w.gearItemId === g.id)
                    }
                    onClick={() =>
                      action.run(async () => {
                        await api("/wardrobe", "POST", { gearItemId: g.id });
                        refresh(rev + 1);
                      })
                    }
                  >
                    <Backpack />
                    {ward.data?.some((w) => w.gearItemId === g.id)
                      ? "В гардеробе"
                      : "В гардероб"}
                  </button>
                  {admin && (
                    <>
                      <button
                        onClick={() => {
                          setEdit(g);
                          window.scrollTo(0, 0);
                        }}
                      >
                        Изменить
                      </button>
                      <button
                        disabled={action.busy}
                        onClick={() =>
                          confirm("Удалить предмет «" + g.name + "»?") &&
                          action.run(async () => {
                            await api("/gear/" + g.id, "DELETE");
                            refresh(rev + 1);
                          })
                        }
                      >
                        Удалить
                      </button>
                    </>
                  )}
                </div>
              </article>
            ))}
          </div>
          {!list.data.content.length && (
            <p>Подходящих предметов нет. Попробуйте изменить фильтры.</p>
          )}
          <Pager
            page={page}
            total={list.data.page.totalElements}
            size={12}
            onChange={setPage}
          />
        </>
      )}
    </>
  );
}
export function Wardrobe() {
  const [rev, set] = useState(0),
    ward = useRead<Ward[]>("/wardrobe", rev),
    a = useAction();
  return (
    <>
      <Header title="Личный гардероб" />
      <Note error={a.error || ward.error} />
      {ward.data ? (
        ward.data.length ? (
          ward.data.map((w) => (
            <article className="row" key={w.id}>
              <Backpack />
              <strong>{w.name}</strong>
              <button
                disabled={a.busy}
                onClick={() =>
                  confirm("Удалить вещь из гардероба?") &&
                  a.run(async () => {
                    await api("/wardrobe/" + w.id, "DELETE");
                    set(rev + 1);
                  })
                }
              >
                Удалить
              </button>
            </article>
          ))
        ) : (
          <p>Добавьте свои вещи из каталога снаряжения.</p>
        )
      ) : (
        !ward.error && <p>Загружаем гардероб…</p>
      )}
    </>
  );
}
