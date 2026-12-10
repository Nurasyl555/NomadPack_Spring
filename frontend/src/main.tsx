import { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import {
  BrowserRouter,
  NavLink,
  Navigate,
  Route,
  Routes,
  useNavigate,
} from "react-router-dom";
import {
  ArrowRight, Eye, EyeOff,
  Backpack,
  Compass,
  Layers,
  LogOut,
  UserRound,
  UsersRound,
} from "lucide-react";
import {
  api,
  label,
  roles,
  tokenKey,
  useRead,
  type Page,
  type Profile,
} from "./data";
import { Brand, Header, Note, options, Pager, useAction } from "./ui";
import { Catalog, Wardrobe } from "./Catalog";
import { TripDetail, Trips } from "./Trips";
import "./style.css";

function Login({
  ready,
  expired,
}: {
  ready: (profile: Profile) => void;
  expired: boolean;
}) {
  const [showPassword,setShowPassword]=useState(false);
  const [reg, setReg] = useState(false),
    a = useAction();
  return (
    <main className="login">
      <section className="photo">
        <Brand />
        <div className="photo-title">
          <span className="rule" />
          <h1>
            Планировщик
            <br />
            экспедиций
          </h1>
        </div>
      </section>
      <section className="signin">
        <div className="loginbox">
          <div className="auth-modes"><button type="button" aria-pressed={!reg} onClick={()=>setReg(false)}>Вход</button><button type="button" aria-pressed={reg} onClick={()=>setReg(true)}>Создать аккаунт</button></div>
          <h2>{reg ? "Создать аккаунт" : "Вход в NomadPack"}</h2>
          <p className="muted">
            {reg
              ? "Зарегистрируйтесь, чтобы создать свой первый поход."
              : "Войдите, чтобы продолжить сборы в поход."}
          </p>
          {expired && <p role="status">Сессия завершилась. Войдите снова.</p>}
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const values = Object.fromEntries(new FormData(e.currentTarget));
              void a.run(async () => {
                if (reg) await api("/auth/register", "POST", values);
                const { accessToken } = await api<{ accessToken: string }>(
                  "/auth/login",
                  "POST",
                  values,
                );
                sessionStorage.setItem(tokenKey, accessToken);
                try {
                  ready(await api("/users/me"));
                } catch (err) {
                  sessionStorage.removeItem(tokenKey);
                  throw err;
                }
              });
            }}
          >
            <label>
              Электронная почта
              <input
                name="email"
                type="email"
                placeholder="name@example.com"
                autoComplete="username"
                required
              />
            </label>
            <label>
              Пароль
              <span className="password-wrap"><input
                name="password"
                type={showPassword?"text":"password"}
                placeholder="Минимум 8 символов"
                autoComplete={reg ? "new-password" : "current-password"}
                minLength={8}
                required
              /></span>
            </label>
            <button className="password-toggle" type="button" aria-pressed={showPassword} onClick={()=>setShowPassword(!showPassword)}>{showPassword?<EyeOff/>:<Eye/>}{showPassword?"Скрыть пароль":"Показать пароль"}</button>
            <Note error={a.error} />
            <button disabled={a.busy} className="primary">
              {reg ? "Зарегистрироваться" : "Войти"}
              <ArrowRight />
            </button>
          </form>

        </div>
      </section>
    </main>
  );
}
function Account({
  user,
  update,
}: {
  user: Profile;
  update: (p: Profile) => void;
}) {
  const [editing, setEditing] = useState(false);
  const a = useAction(),
    [saved, setSaved] = useState(false);
  return (
    <>
      <Header title="Профиль" />
      <section className="profile-card">
        <div className="profile-cover" />
        <div className="profile-body">
          <div className="avatar">
            {(
              user.displayName
                ?.trim()
                .split(/\s+/)
                .slice(0, 2)
                .map((w) => w[0])
                .join("") || user.email[0]
            ).toUpperCase()}
          </div>
          <h2>{user.displayName || user.email}</h2>
          <p>
            {user.displayName && user.email + " · "}
            {label(roles, user.role)}
          </p>
          {!editing && (
            <button
              onClick={() => {
                setSaved(false);
                setEditing(true);
              }}
            >
              {user.displayName ? "Редактировать имя" : "Добавить имя"}
            </button>
          )}
          {editing && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const displayName = new FormData(e.currentTarget).get("name");
                void a.run(async () => {
                  update(await api("/users/me", "PUT", { displayName }));
                  setSaved(true);
                  setEditing(false);
                });
              }}
            >
              <label>
                Имя
                <input
                  name="name"
                  maxLength={100}
                  defaultValue={user.displayName || ""}
                  onChange={() => setSaved(false)}
                />
              </label>
              <Note error={a.error} />
              <button disabled={a.busy} className="primary">
                Сохранить
              </button>
              <button type="button" onClick={() => setEditing(false)}>
                Отмена
              </button>
            </form>
          )}
          {saved && <p role="status">Имя сохранено.</p>}
          <div className="profile-links">
            <NavLink to="/trips">
              <Compass />
              Мои походы
            </NavLink>
            <NavLink to="/wardrobe">
              <Backpack />
              Мой гардероб
            </NavLink>
          </div>
        </div>
      </section>
    </>
  );
}
function Users({ user }: { user: Profile }) {
  const [page, setPage] = useState(0),
    [rev, setRev] = useState(0),
    data = useRead<Page<Profile>>("/users?size=20&page=" + page, rev),
    a = useAction();
  return (
    <>
      <Header title="Пользователи" />
      <Note error={data.error || a.error} />
      {data.data ? (
        <>
          {data.data.content.map((p) => (
            <div className="row" key={p.id}>
              <b>{p.email}</b>
              <label>
                Роль
                <select
                  disabled={p.id === user.id || a.busy}
                  value={p.role}
                  onChange={(e) => {
                    const role = e.target.value;
                    if (confirm("Изменить роль для " + p.email + "?"))
                      void a.run(async () => {
                        await api("/users/" + p.id + "/role", "PATCH", {
                          role,
                        });
                        setRev(rev + 1);
                      });
                  }}
                >
                  {options(roles)}
                </select>
              </label>
            </div>
          ))}
          <Pager
            size={20}
            total={data.data.page.totalElements}
            page={page}
            onChange={setPage}
          />
        </>
      ) : (
        !data.error && <p>Загрузка…</p>
      )}
    </>
  );
}
function App() {
  const nav = useNavigate(),
    [user, setUser] = useState<Profile | null>(null),
    [loading, setLoading] = useState(!!sessionStorage.getItem(tokenKey)),
    [expired, setExpired] = useState(false),
    [bootError, setBootError] = useState("");
  function logout() {
    sessionStorage.removeItem(tokenKey);
    setUser(null);
    nav("/trips", { replace: true });
  }
  useEffect(() => {
    const end = () => {
      sessionStorage.removeItem(tokenKey);
      setUser(null);
      setExpired(true);
    };
    window.addEventListener("session-expired", end);
    if (sessionStorage.getItem(tokenKey))
      api<Profile>("/users/me")
        .then(setUser)
        .catch((e) => {
          if (sessionStorage.getItem(tokenKey)) setBootError(e.message);
        })
        .finally(() => setLoading(false));
    return () => window.removeEventListener("session-expired", end);
  }, []);
  if (loading || bootError)
    return (
      <main className="panel">
        <Notice />
        {bootError ? (
          <>
            <Note error={bootError} />
            <button onClick={() => location.reload()}>Повторить</button>
          </>
        ) : (
          <p>Загружаем профиль…</p>
        )}
      </main>
    );
  if (!user)
    return (
      <Login
        expired={expired}
        ready={(p) => {
          setUser(p);
          setExpired(false);
          nav("/trips");
        }}
      />
    );
  const links = [
    { path: "/trips", title: "Мои походы", icon: Compass },
    { path: "/gear", title: "Каталог", icon: Layers },
    { path: "/wardrobe", title: "Гардероб", icon: Backpack },
    { path: "/profile", title: "Профиль", icon: UserRound },
    ...(user.role === "ROLE_ADMIN"
      ? [{ path: "/users", title: "Пользователи", icon: UsersRound }]
      : []),
  ];
  return (
    <div className="app">
      <aside className="sidebar">
        <Brand />
        <nav>
          {links.map(({ path, title, icon: Icon }) => (
            <NavLink key={path} to={path}>
              <Icon />
              {title}
            </NavLink>
          ))}
        </nav>
        <div className="person">
          <small>{label(roles, user.role)}</small>
          <strong>{user.displayName || user.email}</strong>
          <button onClick={logout}>
            <LogOut />
            Выйти
          </button>
        </div>
      </aside>
      <main className="content">
        <Routes>
          <Route path="/trips" element={<Trips />} />
          <Route path="/trips/:id" element={<TripDetail />} />
          <Route path="/gear" element={<Catalog user={user} />} />
          <Route path="/wardrobe" element={<Wardrobe />} />
          <Route
            path="/profile"
            element={<Account user={user} update={setUser} />}
          />
          {user.role === "ROLE_ADMIN" && (
            <Route path="/users" element={<Users user={user} />} />
          )}
          <Route path="*" element={<Navigate to="/trips" replace />} />
        </Routes>
      </main>
    </div>
  );
}
function Notice() {
  return <Brand />;
}
createRoot(document.getElementById("root")!).render(
  <BrowserRouter>
    <App />
  </BrowserRouter>,
);
import "./journal.css";
