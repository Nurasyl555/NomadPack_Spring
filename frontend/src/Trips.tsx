import { GearPhoto, CategoryIcon } from "./GearPhoto";
import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { ArrowUpRight, Backpack, MapPin, Plus, Star } from "lucide-react";
import {
  api,
  ApiError,
  fmt,
  label,
  seasons,
  useRead,
  type Detail,
  type Gear,
  type Order,
  type Page,
  type Trip,
  type Ward,
} from "./data";
import {
  categories,
  Editor,
  Header,
  Note,
  Pager,
  Status,
  useAction,
  type Field,
} from "./ui";

const tripFields: Field[] = [
  { key: "name", title: "Название похода", maxLength: 160 },
  { key: "destination", title: "Маршрут", maxLength: 160 },
  { key: "season", title: "Сезон", options: seasons },
  {
    key: "minTemperatureC",
    title: "Минимальная температура, °C",
    type: "number",
    min: -100,
    max: 60,
    value: -10,
  },
  {
    key: "maxWeightGrams",
    title: "Лимит веса, г",
    type: "number",
    min: 1,
    value: 15000,
  },
  {
    key: "budget",
    title: "Бюджет",
    type: "number",
    min: 0,
    step: "0.01",
    value: 50000,
  },
];
export function Trips() {
  const nav = useNavigate(),
    [create, setCreate] = useState(false),
    [favorite, setFav] = useState(false),
    [page, setPage] = useState(0);
  const star = useAction(),
    [rev, setRev] = useState(0);
  const trips = useRead<Page<Trip>>(
    "/expeditions?size=12&page=" + page + (favorite ? "&favorite=true" : ""),
    rev,
  );
  return (
    <>
      <section className="hero">
        <div>
          <h1>Мои походы</h1>
          <button className="primary" onClick={() => setCreate(true)}>
            <Plus />
            Создать поход
          </button>
        </div>
      </section>
      {create && (
        <section className="panel">
          <h2>Новый поход</h2>
          <Editor
            fields={tripFields}
            submit="Сохранить поход"
            onSave={async (v) => {
              const t = await api<Trip>("/expeditions", "POST", v);
              nav("/trips/" + t.id);
            }}
          />
          <button onClick={() => setCreate(false)}>Отмена</button>
        </section>
      )}
      <div className="tabs">
        {["Все походы", "Избранные"].map((t, i) => (
          <button
            key={t}
            aria-pressed={favorite === !!i}
            onClick={() => {
              setFav(!!i);
              setPage(0);
            }}
          >
            {t}
          </button>
        ))}
      </div>
      <Note error={star.error || trips.error} />
      {trips.data ? (
        <>
          <div className="cards">
            {trips.data.content.map((t) => (
              <article className="trip-entry" key={t.id}>
                <button
                  className="trip-star"
                  aria-label="Избранное"
                  aria-pressed={t.favorite}
                  disabled={star.busy}
                  onClick={() =>
                    star.run(async () => {
                      await api("/expeditions/" + t.id + "/favorite", "PATCH");
                      setRev(rev + 1);
                    })
                  }
                >
                  <Star size={18} fill={t.favorite ? "currentColor" : "none"} />
                </button>
                <Link className="panel tripcard" to={"/trips/" + t.id}>
                  <Status value={t.status} />
                  <h2>{t.name}</h2>
                  <p>
                    <MapPin size={15} /> {t.destination}
                  </p>
                  <footer>
                    {label(seasons, t.season)} · {t.minTemperatureC} °C{" "}
                    <ArrowUpRight />
                  </footer>
                </Link>
              </article>
            ))}
          </div>
          {!trips.data.content.length && (
            <section className="empty">
              <Backpack />
              <h2>
                {favorite
                  ? "Пока нет избранных походов"
                  : "Запланируйте первый поход"}
              </h2>
              <p>
                {favorite
                  ? "Отметьте звёздочкой поход, который хотите сохранить."
                  : "Укажите маршрут, вес рюкзака и бюджет, затем выберите снаряжение."}
              </p>
            </section>
          )}
          <Pager
            page={page}
            total={trips.data.page.totalElements}
            size={12}
            onChange={setPage}
          />
        </>
      ) : (
        !trips.error && <p>Загружаем походы…</p>
      )}
    </>
  );
}
function Picker({
  add,
  busy,
  close,
  error,
  notice,
}: {
  notice: string;
  add: (id: number, source: string, quantity: number, name: string) => void;
  busy: boolean;
  close: () => void;
  error: string;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [cat, setCat] = useState("SLEEPING_BAG"),
    [page, setPage] = useState(0),
    [source, setSource] = useState("RENTAL"),
    [quantity, setQuantity] = useState(1);
  useEffect(() => {
    const el = dialog.current!;
    el.showModal();
    return () => el.close();
  }, []);
  const catalog = useRead<Page<Gear>>(
    source === "RENTAL"
      ? "/gear?size=20&page=" + page + "&category=" + cat
      : null,
  );
  const ward = useRead<Ward[]>(source === "OWNED" ? "/wardrobe" : null);
  const items =
    source === "RENTAL"
      ? catalog.data?.content.map((g) => ({
          id: g.id,
          name: g.name,
          meta:
            fmt(g.weightGrams) +
            " г · " +
            g.minTemperatureC +
            " °C · аренда " +
            fmt(g.rentalPrice),
          available: g.availableQuantity,
        }))
      : ward.data?.map((w) => ({
          id: w.gearItemId,
          name: w.name,
          meta: "Из личного гардероба",
          available: undefined,
        }));
  return (
    <dialog
      ref={dialog}
      className="equipment-drawer"
      aria-labelledby="pick-title"
      onCancel={(e) => {
        e.preventDefault();
        close();
      }}
    >
      <header>
        <h2 id="pick-title">Добавить снаряжение</h2>
        <button onClick={close} aria-label="Закрыть панель">
          ✕
        </button>
      </header>
      <div className="drawer-controls">
        <label>
          Источник
          <select value={source} onChange={(e) => setSource(e.target.value)}>
            <option value="RENTAL">Аренда</option>
            <option value="OWNED">Мой гардероб</option>
          </select>
        </label>
        <label>
          Количество
          <input
            type="number"
            min={1}
            max={20}
            value={quantity || ""}
            onChange={(e) => setQuantity(Number(e.target.value))}
          />
        </label>
      </div>
      {source === "RENTAL" && (
        <div className="chips drawer-cats">
          {Object.entries(categories).map(([k, title]) => (
            <button
              key={k}
              aria-pressed={cat === k}
              onClick={() => {
                setCat(k);
                setPage(0);
              }}
            >
              <CategoryIcon category={k} />
              {title}
            </button>
          ))}
        </div>
      )}
      <p role="status" className="added-notice">
        {notice}
      </p>
      <Note error={error || catalog.error || ward.error} />
      <div className="drawer-list">
        {items?.map((i) => (
          <article key={i.id}>
            <GearPhoto small name={i.name} />
            <div>
              <strong>{i.name}</strong>
              <small>{i.meta}</small>
            </div>
            <button
              disabled={
                busy ||
                !Number.isInteger(quantity) ||
                quantity < 1 ||
                quantity > 20 ||
                i.available === 0
              }
              aria-label={"Добавить " + i.name}
              onClick={() => add(i.id, source, quantity, i.name)}
            >
              <Plus size={15} />
              Добавить
            </button>
          </article>
        ))}
        {!items?.length && (
          <p>{items ? "Нет вещей в этой категории" : "Загружаем вещи…"}</p>
        )}
      </div>
      {catalog.data && (
        <Pager
          page={page}
          total={catalog.data.page.totalElements}
          size={20}
          onChange={setPage}
        />
      )}
    </dialog>
  );
}
function Stock({ id }: { id: number }) {
  const item = useRead<Gear>("/gear/" + id);
  return (
    <span>
      {item.error ||
        "Свободно: " +
          (item.data ? (item.data.availableQuantity ?? "Нет данных") : "…")}
    </span>
  );
}
function Rental({ trip }: { trip: Detail }) {
  const [order, setOrder] = useState<Order>(),
    [err, setErr] = useState(""),
    [refresh, setRefresh] = useState(0);
  useEffect(() => {
    let live = true;
    let timer: ReturnType<typeof setTimeout>;
    let tries = 0;
    async function load() {
      try {
        const o = await api<Order>("/rentals/by-expedition/" + trip.id);
        if (live) {
          setOrder(o);
          setErr("");
        }
      } catch (e) {
        if (!live) return;
        if (e instanceof ApiError && e.status === 404 && tries++ < 20) {
          timer = setTimeout(load, 1500);
        } else setErr(e instanceof Error ? e.message : "Ошибка аренды");
      }
    }
    void load();
    return () => {
      live = false;
      clearTimeout(timer);
    };
  }, [trip.id, trip.status, refresh]);
  return (
    <section className="panel">
      <h2>Заказ аренды</h2>
      <Note error={err} />
      {order ? (
        <>
          <Status value={order.status} />
          {order.lines.map((l) => (
            <p key={l.id}>
              {l.gearName} × {l.quantity} · {fmt(l.lineTotal)} ·{" "}
              <Stock key={refresh} id={l.gearItemId} />
            </p>
          ))}
          <p>
            Сумма: <b>{fmt(order.totalAmount)}</b>
          </p>
          {order.rejectionReason && (
            <p className="error">
              {order.rejectionReason === "INSUFFICIENT_BUDGET"
                ? "Бюджета недостаточно для аренды"
                : order.rejectionReason}
            </p>
          )}
        </>
      ) : (
        !err && <p>Получаем заказ…</p>
      )}
      <button onClick={() => setRefresh(refresh + 1)}>
        Обновить заказ и остатки
      </button>
    </section>
  );
}
export function TripDetail() {
  const { id } = useParams(),
    path = "/expeditions/" + id,
    nav = useNavigate(),
    a = useAction();
  const [picker, setPicker] = useState(false),
    [notice, setNotice] = useState("");
  const [trip, setTrip] = useState<Detail>(),
    [error, setError] = useState(""),
    [edit, setEdit] = useState(false),
    [poll, setPoll] = useState(0),
    [slow, setSlow] = useState(false);
  useEffect(() => {
    let live = true;
    let timer: ReturnType<typeof setTimeout>;
    let count = 0;
    setSlow(false);
    setError("");
    async function load() {
      try {
        const t = await api<Detail>(path);
        if (!live) return;
        setTrip(t);
        if (t.status === "PENDING_PROVISIONING") {
          if (count++ < 30) timer = setTimeout(load, 1500);
          else setSlow(true);
        }
      } catch (e) {
        if (live) setError((e as Error).message);
      }
    }
    void load();
    return () => {
      live = false;
      clearTimeout(timer);
    };
  }, [path, poll]);
  if (!trip)
    return (
      <>
        <Note error={error} />
        {!error && <p>Загружаем поход…</p>}
      </>
    );
  const editable = ["DRAFT", "PACKING_FAILED"].includes(trip.status);
  async function reload() {
    setTrip(await api<Detail>(path));
  }
  const cost = trip.loadout.reduce(
    (sum, l) => sum + (l.source === "RENTAL" ? l.rentalPrice * l.quantity : 0),
    0,
  );
  const groups = new Map<string, Detail["loadout"]>();
  for (const item of trip.loadout) {
    const group = groups.get(item.category);
    if (group) group.push(item);
    else groups.set(item.category, [item]);
  }
  const breakdown = Array.from(groups, ([category, items]) => ({
    category,
    items,
    grams: items.reduce(
      (sum, item) => sum + item.quantity * item.weightGrams,
      0,
    ),
  }));
  return (
    <>
      <Link to="/trips">← Мои походы</Link>
      <section className="trip-cover">
        <Header title={trip.name}>
          <button
            aria-label="Избранное"
            aria-pressed={trip.favorite}
            disabled={a.busy}
            onClick={() =>
              a.run(async () => setTrip(await api(path + "/favorite", "PATCH")))
            }
          >
            <Star fill={trip.favorite ? "currentColor" : "none"} />
          </button>
          {editable && <button onClick={() => setEdit(!edit)}>Изменить</button>}
          {(editable || trip.status === "CANCELLED") && (
            <button
              disabled={a.busy}
              onClick={() =>
                confirm("Удалить поход?") &&
                a.run(async () => {
                  await api(path, "DELETE");
                  nav("/trips");
                })
              }
            >
              Удалить
            </button>
          )}
        </Header>
        <p>
          <MapPin size={16} /> {trip.destination} ·{" "}
          {label(seasons, trip.season)} · {trip.minTemperatureC} °C
        </p>
      </section>
      {edit && (
        <section className="panel">
          <Editor
            fields={tripFields.map((f) => ({
              ...f,
              value: trip[f.key as keyof Trip] as string | number,
            }))}
            submit="Сохранить изменения"
            onSave={async (v) => {
              setTrip(await api(path, "PUT", v));
              setEdit(false);
            }}
          />
        </section>
      )}
      <div className="split pack-workspace">
        <section className="panel kit">
          <header className="kit-head">
            <h2>Мой рюкзак</h2>
            {editable && (
              <button
                className="primary"
                onClick={() => {
                  setPicker(true);
                  setNotice("");
                }}
              >
                <Plus />
                Добавить снаряжение
              </button>
            )}
          </header>
          {!trip.loadout.length && (
            <p className="empty-kit">
              Рюкзак пока пуст. Начните со спальника и палатки для{" "}
              {trip.minTemperatureC} °C.
            </p>
          )}
          {breakdown.map(({ category, items, grams }) => (
            <section className="kit-group" key={category}>
              <header>
                <h3>
                  <CategoryIcon category={category} />{" "}
                  {label(categories, category)}
                </h3>
                <span>{fmt(grams)} г</span>
              </header>
              {items.map((l) => (
                <div className="row packed" key={l.id}>
                  <GearPhoto small name={l.name} category={l.category} />
                  <div>
                    <b>{l.name}</b>
                    <p>
                      {l.source === "OWNED" ? "Своя вещь" : "Аренда"} ·{" "}
                      {l.quantity} шт. · {fmt(l.weightGrams * l.quantity)} г
                    </p>
                  </div>
                  {editable && (
                    <button
                      disabled={a.busy}
                      onClick={() =>
                        a.run(async () => {
                          await api(path + "/loadout/" + l.id, "DELETE");
                          await reload();
                        })
                      }
                    >
                      Убрать
                    </button>
                  )}
                </div>
              ))}
            </section>
          ))}
          {editable && picker && (
            <Picker
              notice={notice}
              error={a.error}
              close={() => setPicker(false)}
              busy={a.busy}
              add={(gearItemId, source, quantity, name) =>
                a.run(async () => {
                  setTrip(
                    await api(path + "/loadout", "POST", {
                      gearItemId,
                      source,
                      quantity,
                    }),
                  );
                  setNotice(name + " — в рюкзаке");
                })
              }
            />
          )}
        </section>
        <aside className="panel summary">
          <Status value={trip.status} />
          <h2>Сводка похода</h2>
          <p>
            Вес рюкзака{" "}
            <strong>
              {fmt(trip.totalWeightGrams / 1000)} из{" "}
              {fmt(trip.maxWeightGrams / 1000)} кг
            </strong>
          </p>
          <progress
            aria-label="Использованный лимит веса"
            max={trip.maxWeightGrams}
            value={trip.totalWeightGrams}
          />
          {breakdown.length > 0 && (
            <div className="weight-legend">
              <h3>Вес по категориям</h3>
              {breakdown.map(({ category, grams }) => (
                <div key={category}>
                  <span>{label(categories, category)}</span>
                  <b>{fmt(grams)} г</b>
                  <meter
                    min={0}
                    max={Math.max(1, trip.totalWeightGrams)}
                    value={grams}
                    aria-label={label(categories, category)}
                  />
                </div>
              ))}
            </div>
          )}
          <p>
            Аренда / бюджет{" "}
            <strong>
              {fmt(cost)} из {fmt(trip.budget)}
            </strong>
          </p>
          <ul className="readiness">
            {[
              ["TENT", "Палатка"],
              ["SLEEPING_BAG", "Спальник"],
            ].map(([key, title]) => {
              const ok = trip.loadout.some(
                (i) =>
                  i.category === key &&
                  i.minTemperatureC <= trip.minTemperatureC,
              );
              return (
                <li key={key}>
                  {ok ? "✓" : "○"} {title} для {trip.minTemperatureC} °C ·{" "}
                  {ok ? "в рюкзаке" : "требуется"}
                </li>
              );
            })}
          </ul>
          <Note error={a.error || error} />
          {editable && (
            <div className="confirm-dock">
              <span>
                {fmt(trip.totalWeightGrams / 1000)} из{" "}
                {fmt(trip.maxWeightGrams / 1000)} кг
              </span>
              <button
                className="primary"
                disabled={a.busy}
                onClick={() =>
                  a.run(async () => {
                    await api(path + "/confirm", "POST", {
                      paymentToken: "TEST_OK",
                    });
                    await reload();
                    setPoll(poll + 1);
                  })
                }
              >
                Подтвердить поход
              </button>
            </div>
          )}
          {(slow || error) && (
            <button onClick={() => setPoll(poll + 1)}>Обновить статус</button>
          )}
        </aside>
      </div>
      {["READY_FOR_EXPEDITION", "PACKING_FAILED"].includes(trip.status) && (
        <Rental trip={trip} />
      )}
    </>
  );
}
