import { GearPhoto, CategoryIcon } from "./GearPhoto";
import { Link } from "react-router-dom";
import { useState } from "react";
import { Backpack, Plus, SlidersHorizontal } from "lucide-react";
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
  const [showFilters, setShowFilters] = useState(false);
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
      <section className="catalog-cover">
        <Header title="Каталог снаряжения">
          <a href="/gear/credits.txt" target="_blank" rel="noreferrer">
            Об изображениях
          </a>
          {(admin || user.role === "ROLE_GUIDE") && (
            <button onClick={() => setEdit("new")}>
              <Plus />
              Создать предмет
            </button>
          )}
        </Header>
      </section>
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
      <div className="catalog-toolbar">
        <div
          className="category-strip"
          role="group"
          aria-label="Категории снаряжения"
        >
          {Object.entries({ "": "Все вещи", ...categories }).map(
            ([key, title]) => (
              <button
                key={key}
                aria-pressed={(filter.category || "") === key}
                onClick={() => change("category", key)}
              >
                {key && <CategoryIcon category={key} />}
                {title}
              </button>
            ),
          )}
        </div>
        <button
          className="refine"
          aria-expanded={showFilters}
          aria-controls="advanced-filters"
          onClick={() => setShowFilters(!showFilters)}
        >
          <SlidersHorizontal /> Фильтры · {Object.keys(filter).length}
        </button>
      </div>
      <div
        className={"outfitter shop-layout " + (showFilters ? "refining" : "")}
      >
        {showFilters && (
          <form
            className="refine-panel"
            id="advanced-filters"
            key={JSON.stringify(filter)}
            onSubmit={(e) => {
              e.preventDefault();
              const values = Object.fromEntries(
                new FormData(e.currentTarget),
              ) as Record<string, string>;
              if (
                values.minPrice &&
                values.maxPrice &&
                Number(values.minPrice) > Number(values.maxPrice)
              ) {
                const max = e.currentTarget.elements.namedItem(
                  "maxPrice",
                ) as HTMLInputElement;
                max.setCustomValidity(
                  "Максимальная цена должна быть больше или равна минимальной",
                );
                max.reportValidity();
                return;
              }
              const next: Record<string, string> = {};
              if (filter.category) next.category = filter.category;
              for (const [k, v] of Object.entries(values)) if (v) next[k] = v;
              setFilter(next);
              setPage(0);
              setShowFilters(false);
            }}
          >
            <h2>Параметры подбора</h2>
            {[
              ["season", "Сезон", seasons],
              ["waterproofRating", "Влагозащита", water],
            ].map(([k, t, opts]) => (
              <label key={String(k)}>
                {String(t)}
                <select name={String(k)} defaultValue={filter[String(k)] || ""}>
                  <option value="">Любая характеристика</option>
                  {options(opts as Record<string, string>)}
                </select>
              </label>
            ))}
            <label>
              Вес до, г
              <input
                type="number"
                name="maxWeightGrams"
                min="0"
                defaultValue={filter.maxWeightGrams}
                placeholder="Без ограничения"
              />
            </label>
            <fieldset
              onInput={(e) =>
                e.currentTarget
                  .querySelector<HTMLInputElement>("input[name=maxPrice]")
                  ?.setCustomValidity("")
              }
            >
              <legend>Цена аренды</legend>
              {[
                ["minPrice", "Цена от"],
                ["maxPrice", "Цена до"],
              ].map(([k, t]) => (
                <input
                  key={k}
                  type="number"
                  aria-label={t}
                  placeholder={t}
                  name={k}
                  min="0"
                  step="0.01"
                  defaultValue={filter[k]}
                />
              ))}
            </fieldset>
            <button className="primary">Применить</button>
          </form>
        )}
        <div className="shop-results">
          <div className="chips">
            {Object.entries(filter).map(([k, v]) => (
              <button
                key={k}
                onClick={() => change(k, "")}
                aria-label={"Удалить фильтр " + v}
              >
                {label({ ...categories, ...seasons, ...water }, v)}{" "}
                {
                  (
                    {
                      maxWeightGrams: "г максимум",
                      minPrice: "цена от",
                      maxPrice: "цена до",
                    } as Record<string, string>
                  )[k]
                }{" "}
                ×
              </button>
            ))}
            {Object.keys(filter).length > 0 && (
              <button
                onClick={() => {
                  setFilter({});
                  setPage(0);
                }}
              >
                Сбросить все
              </button>
            )}
          </div>
          <Note error={action.error || list.error || ward.error} />
          {!list.data && !list.error && <p>Загружаем каталог…</p>}
          {list.data && (
            <>
              <p className="muted">
                Найдено предметов: {list.data.page.totalElements}
              </p>
              <div className="shop-grid">
                {list.data.content.map((g) => (
                  <article className="panel product" key={g.id}>
                    <GearPhoto name={g.name} category={g.category} />
                    <small>{label(categories, g.category)}</small>
                    <h2>{g.name}</h2>
                    <p>
                      {fmt(g.weightGrams)} г · {g.minTemperatureC} °C ·{" "}
                      {label(seasons, g.season)}
                    </p>
                    <details>
                      <summary>Характеристики</summary>
                      <p>
                        {label(water, g.waterproofRating)} ·{" "}
                        {fmt(g.volumeLiters)} л · износ {g.wearPercent}%
                      </p>
                    </details>
                    <p className="rent-price">
                      Цена аренды <b>{fmt(g.rentalPrice)}</b>
                    </p>
                    <p className="availability">
                      {g.availableQuantity === 0
                        ? "Нет свободных"
                        : "Свободно: " +
                          (g.availableQuantity ?? "Нет данных")}{" "}
                      · В резерве: {g.reservedQuantity ?? "Нет данных"}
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
                            await api("/wardrobe", "POST", {
                              gearItemId: g.id,
                            });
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
        </div>
      </div>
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
              <GearPhoto small name={w.name} />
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
          <p>
            <Link className="catalog-cta" to="/gear">
              Выбрать в каталоге →
            </Link>
          </p>
        )
      ) : (
        !ward.error && <p>Загружаем гардероб…</p>
      )}
    </>
  );
}
