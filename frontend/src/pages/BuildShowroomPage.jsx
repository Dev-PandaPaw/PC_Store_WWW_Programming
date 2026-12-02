import {
  lazy,
  Suspense,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import {
  Box,
  Camera,
  Check,
  ChevronRight,
  CircuitBoard,
  Cpu,
  Download,
  Fan,
  HardDrive,
  Layers3,
  Maximize,
  MemoryStick,
  Monitor,
  PackageOpen,
  Plug,
  Power,
  Redo2,
  RotateCcw,
  ScanLine,
  Search,
  Share2,
  ShoppingCart,
  SlidersHorizontal,
  Undo2,
  X,
  ZoomIn,
  ZoomOut,
} from "lucide-react";
import Breadcrumbs from "../components/Breadcrumbs";
import { resolveProductImage } from "../assets/productImages";
import { formatVND } from "../utils/cart";
import { useCart } from "../contexts/cartContextStore";
import { useAuth } from "../contexts/authContextStore";
import { useCatalog } from "../contexts/catalogContextStore";
import { createAddOperationId } from "../utils/cartAddIdempotency";
import { showroomPresets } from "../utils/showroomPresets";
import {
  downloadShowroomFile,
  readShowroomDraft,
  restoreSlugs,
  showroomConfigBlob,
  showroomSavedKey,
  writeShowroomDraft,
} from "../utils/showroomDraft";
import http from "../services/http";
import "../styles/build-showroom.css";

const Scene = lazy(() => import("../components/showroom/ShowroomScene"));
const groups = [
  ["case", "Vỏ máy", Box],
  ["mainboard", "Mainboard", CircuitBoard],
  ["cpu", "CPU", Cpu],
  ["ram", "RAM", MemoryStick],
  ["storage", "Ổ lưu trữ", HardDrive],
  ["vga", "Card đồ họa", Monitor],
  ["psu", "Nguồn", Plug],
  ["cooling", "Tản nhiệt", Fan],
];
const pickerGroups = [...groups, ["monitor", "Màn hình", Monitor]];
const labels = Object.fromEntries(
  pickerGroups.map(([key, label]) => [key, label]),
);
const vietnameseNames = new Intl.Collator("vi");
const partPrice = (part) =>
  part.manufacturerSource ? "Mẫu 3D" : formatVND(part.price);
const sample = showroomPresets[0].slugs;
const defaultRgb = {
  mode: "rainbow",
  color: "#77dfff",
  brightness: 0.65,
  speed: 0.35,
};
const CHECK_COMPATIBILITY = true;
const compatibilityDemo = import.meta.env.DEV && !CHECK_COMPATIBILITY;
const statusText = {
  compatible: "PASS · Đã qua kiểm tra danh mục",
  incompatible: "Có xung đột linh kiện",
  incomplete: "Chưa đủ linh kiện",
  unknown: "Cần xác minh thông số",
  warning: "Có linh kiện hết hàng",
  checking: "Đang kiểm tra",
  failed: "Chưa kiểm tra được",
};

function readSaved(scope) {
  try {
    return (
      localStorage.getItem(showroomSavedKey(scope)) ??
      (scope === "guest" ? localStorage.getItem("pixelcore:showroom:v1") : null)
    );
  } catch {
    return null;
  }
}

function draftStorage() {
  try {
    return window.localStorage;
  } catch {
    return null;
  }
}

function Tool({ label, icon: Icon, onClick, pressed, disabled }) {
  return (
    <button
      type="button"
      className="showroom-tool"
      title={label}
      aria-label={label}
      aria-pressed={pressed}
      onClick={onClick}
      disabled={disabled}
    >
      <Icon size={17} />
    </button>
  );
}

export default function BuildShowroomPage() {
  const { user, loading } = useAuth();
  const [params] = useSearchParams();
  const shared = params.get("parts");
  const scope = user?.id ?? "guest";
  if (loading) return <p role="status">Đang mở phòng Build PC 3D…</p>;
  return (
    <BuildShowroom
      key={JSON.stringify([scope, shared])}
      scope={scope}
      shared={shared}
    />
  );
}

function BuildShowroom({ scope, shared }) {
  const navigate = useNavigate();
  const { PRODUCTS } = useCatalog();
  const cart = useCart();
  const [history, setHistory] = useState(() =>
    readShowroomDraft(
      draftStorage(),
      scope,
      shared,
      readSaved(scope) ?? sample,
    ),
  );
  const [catalog, setCatalog] = useState([]);
  const [catalogState, setCatalogState] = useState("loading");
  const [attempt, setAttempt] = useState(0);
  const [slot, setSlot] = useState("case");
  const [tab, setTab] = useState("parts");
  const [query, setQuery] = useState("");
  const [notice, setNotice] = useState("");
  const [addingBuild, setAddingBuild] = useState(false);
  const [refreshingCart, setRefreshingCart] = useState(false);
  const [check, setCheck] = useState(null);
  const [sceneReady, setSceneReady] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [rgbTarget, setRgbTarget] = useState("all");
  const [command, setCommand] = useState();
  const [view, setView] = useState("perspective");
  const [options, setOptions] = useState({
    desk: false,
    exploded: false,
    glass: true,
    rotate: false,
    power: true,
    hidden: [],
    quality: "high",
    rgb: { all: defaultRgb },
  });
  const viewport = useRef(null);
  const capture = useRef(null);
  const settingsDialog = useRef(null);
  const monitorPrompt = useRef(null);
  const picker = useRef(null);
  const presetPicker = useRef(null);
  const cartLock = useRef(false);
  const packAttempt = useRef(null);
  const monitors = useMemo(
    () => PRODUCTS.filter((product) => product.category === "monitor"),
    [PRODUCTS],
  );
  const catalogBySlug = useMemo(
    () => new Map(catalog.map((part) => [part.slug, part])),
    [catalog],
  );
  const presets = useMemo(
    () =>
      showroomPresets.map((preset) => {
        const presetParts = preset.slugs.map((slug) => catalogBySlug.get(slug));
        const available = presetParts.every(Boolean);
        const unavailable =
          available &&
          presetParts.some(
            (part) => part.manufacturerSource || part.stockOnHand <= 0,
          );
        return { ...preset, available, unavailable };
      }),
    [catalogBySlug],
  );
  const parts = useMemo(() => {
    const selected = history.current
      .map((slug) => catalogBySlug.get(slug))
      .filter(Boolean);
    return Object.fromEntries(
      groups.flatMap(([key]) => {
        const part = selected.find((product) => product.category === key);
        return part ? [[key, part]] : [];
      }),
    );
  }, [catalogBySlug, history.current]);
  const monitor = monitors.find((product) =>
    history.current.includes(product.slug),
  );
  const components = Object.values(parts);
  const current = monitor ? [...components, monitor] : components;
  const total = current.reduce((sum, part) => sum + part.price, 0);
  const referenceCount = current.filter(
    (part) => part.manufacturerSource,
  ).length;
  const displayTotal =
    referenceCount > 0 && total === 0 ? "Chưa có giá" : formatVND(total);
  const missingSelection =
    catalogState === "ready" && current.length < history.current.length;
  const key = components.map((part) => part.id).join(",");
  const report = !compatibilityDemo && check?.key === key ? check.data : null;
  const status = !key
    ? "incomplete"
    : compatibilityDemo
      ? "compatible"
      : report?.status || "checking";
  const rgb = options.rgb[rgbTarget] || options.rgb.all;
  const settings = useMemo(
    () => ({ ...options, active: slot }),
    [options, slot],
  );
  const cartParts = current.filter(
    (part) =>
      !part.manufacturerSource && part.price > 0 && part.stockOnHand > 0,
  );
  const blockedParts = current.length - cartParts.length;
  const canAddPack =
    !compatibilityDemo &&
    cart.ready &&
    !cart.syncing &&
    cartParts.length >= 2 &&
    !blockedParts &&
    !missingSelection &&
    ["compatible", "unknown"].includes(status);
  const cartBlockedMessage =
    catalogState === "loading"
      ? "Đang tải danh mục linh kiện."
      : catalogState === "failed"
        ? "Chưa tải được danh mục linh kiện. Hãy thử tải lại danh mục."
        : compatibilityDemo && key
          ? "Chế độ demo chỉ dùng để trình diễn kết quả tương thích."
          : !cart.ready
            ? "Giỏ hàng chưa sẵn sàng. Tải lại giỏ hàng để tiếp tục."
            : cart.syncing
              ? "Đang đồng bộ giỏ hàng. Vui lòng chờ trong giây lát."
              : status === "checking"
                ? "Đang kiểm tra tương thích của cấu hình."
                : status === "incompatible"
                  ? "Hãy thay linh kiện bị xung đột trước khi thêm vào giỏ hàng."
                  : "";

  useEffect(() => {
    const oldTitle = document.title;
    document.title = "Build PC 3D | PixelCore";
    return () => {
      document.title = oldTitle;
    };
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    setCatalogState("loading");
    http
      .get("/catalog/showroom/parts", {
        signal: controller.signal,
        timeout: 15000,
      })
      .then(({ data }) => {
        if (controller.signal.aborted) return;
        setCatalog(
          data.map(({ product, dimensions, manufacturerSource }) => ({
            ...product,
            dimensions,
            manufacturerSource,
            image: resolveProductImage(product.image),
          })),
        );
        setCatalogState("ready");
      })
      .catch(() => {
        if (!controller.signal.aborted) setCatalogState("failed");
      });
    return () => controller.abort();
  }, [attempt]);

  useEffect(() => {
    writeShowroomDraft(draftStorage(), scope, shared, history);
  }, [scope, shared, history]);

  useEffect(() => {
    if (!key || compatibilityDemo) return;
    const controller = new AbortController();
    const query = new URLSearchParams(key.split(",").map((id) => ["id", id]));
    const timer = setTimeout(() => {
      http
        .get(`/catalog/showroom/compatibility?${query}`, {
          signal: controller.signal,
          timeout: 15000,
        })
        .then(({ data }) => {
          if (!controller.signal.aborted) setCheck({ key, data });
        })
        .catch(() => {
          if (!controller.signal.aborted)
            setCheck({ key, data: { status: "failed", checks: [] } });
        });
    }, 160);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [key, attempt]);

  useEffect(() => {
    if (settingsOpen && !settingsDialog.current.open)
      settingsDialog.current.showModal();
  }, [settingsOpen]);

  const selectSlot = useCallback((next) => {
    setSlot(next);
    setQuery("");
    setTab("parts");
  }, []);

  const chooseMonitor = useCallback(async () => {
    if (document.fullscreenElement === viewport.current)
      await document.exitFullscreen().catch(() => {});
    selectSlot("monitor");
    requestAnimationFrame(() => {
      picker.current?.querySelector("input")?.focus({ preventScroll: true });
      picker.current?.scrollIntoView({ block: "nearest" });
    });
  }, [selectSlot]);
  const pickFromScene = useCallback(
    (next) => {
      if (next === "monitor") chooseMonitor();
      else selectSlot(next);
    },
    [chooseMonitor, selectSlot],
  );

  function update(slugs) {
    if (cartLock.current) return;
    setHistory((previous) => ({
      past: [...previous.past.slice(-39), previous.current],
      current: slugs,
      future: [],
    }));
    setNotice("");
  }

  function slugsWithoutCategory(category) {
    const known = new Map(
      [...PRODUCTS, ...catalog].map((part) => [part.slug, part]),
    );
    return history.current.filter(
      (slug) => known.get(slug)?.category !== category,
    );
  }

  function replace(part) {
    if (history.current.includes(part.slug) || cartLock.current) return;
    // Preserve selections whose details are still loading when a monitor is changed.
    update([...slugsWithoutCategory(part.category), part.slug]);
    setOptions((previous) =>
      previous.hidden.includes(part.category)
        ? {
            ...previous,
            hidden: previous.hidden.filter((item) => item !== part.category),
          }
        : previous,
    );
  }

  function selectPreset(preset) {
    if (preset.slugs.every((slug) => history.current.includes(slug))) return;
    update(monitor ? [...preset.slugs, monitor.slug] : preset.slugs);
  }

  function openPresets() {
    setTab("summary");
    requestAnimationFrame(() => {
      presetPicker.current?.scrollIntoView({ block: "nearest" });
      presetPicker.current
        ?.querySelector("button:not(:disabled)")
        ?.focus({ preventScroll: true });
    });
  }

  function move(back) {
    if (cartLock.current) return;
    setHistory((previous) => {
      if (back && previous.past.length)
        return {
          past: previous.past.slice(0, -1),
          current: previous.past.at(-1),
          future: [previous.current, ...previous.future],
        };
      if (!back && previous.future.length)
        return {
          past: [...previous.past, previous.current],
          current: previous.future[0],
          future: previous.future.slice(1),
        };
      return previous;
    });
  }

  function setFlag(flag) {
    setOptions((previous) => ({ ...previous, [flag]: !previous[flag] }));
  }

  function changeRgb(field, value) {
    setOptions((previous) => ({
      ...previous,
      rgb:
        rgbTarget === "all"
          ? { all: { ...previous.rgb.all, [field]: value } }
          : {
              ...previous.rgb,
              [rgbTarget]: {
                ...(previous.rgb[rgbTarget] || previous.rgb.all),
                [field]: value,
              },
            },
    }));
  }

  function save() {
    try {
      localStorage.setItem(showroomSavedKey(scope), history.current.join(","));
      setNotice("Đã lưu cấu hình trên thiết bị này.");
    } catch {
      setNotice("Trình duyệt không cho phép lưu cấu hình.");
    }
  }

  function loadSaved() {
    const saved = readSaved(scope);
    if (saved === null) {
      setNotice("Bạn chưa lưu cấu hình nào trên thiết bị này.");
      return;
    }
    update(restoreSlugs(saved));
    setNotice("Đã tải cấu hình đã lưu.");
  }

  async function share() {
    const url = new URL(window.location.href);
    url.search = new URLSearchParams({
      parts: current.map((part) => part.slug).join(","),
    });
    try {
      await navigator.clipboard.writeText(url.href);
      setNotice("Đã sao chép liên kết cấu hình.");
    } catch {
      setNotice(url.href);
    }
  }

  function exportParts() {
    const totalLabel = referenceCount ? "Tạm tính món có giá" : "Tổng giá";
    try {
      downloadShowroomFile(
        showroomConfigBlob(
          current,
          labels,
          partPrice,
          totalLabel,
          displayTotal,
        ),
        "pixelcore-custom-pc.txt",
      );
      setNotice("Đã gửi tệp cấu hình đến trình duyệt để tải xuống.");
    } catch {
      setNotice("Chưa tải được tệp cấu hình. Vui lòng thử lại.");
    }
  }

  async function reconnectCart() {
    if (cartLock.current) return;
    cartLock.current = true;
    setRefreshingCart(true);
    try {
      await cart.refresh();
    } finally {
      cartLock.current = false;
      setRefreshingCart(false);
    }
  }

  async function goToCart() {
    if (cartLock.current || catalogState !== "ready" || !canAddPack) return;
    cartLock.current = true;
    setAddingBuild(true);
    setNotice("");
    try {
      const productIds = cartParts.map((part) => part.id);
      const signature = productIds.join(",");
      if (packAttempt.current?.signature !== signature) {
        packAttempt.current = { signature, id: createAddOperationId() };
      }
      const packId = packAttempt.current.id;
      const { success, message } = await cart.addPack(packId, productIds);
      if (!success) {
        setNotice(`Chưa thêm được bộ PC. ${message || "Vui lòng thử lại."}`);
        return;
      }
      packAttempt.current = null;
      navigate("/cart", { state: { addedPackId: packId } });
    } catch {
      setNotice("Chưa đồng bộ được giỏ hàng. Vui lòng thử lại.");
    } finally {
      cartLock.current = false;
      setAddingBuild(false);
    }
  }

  async function fullscreen() {
    try {
      if (document.fullscreenElement) await document.exitFullscreen();
      else await viewport.current.requestFullscreen();
    } catch {
      setNotice("Trình duyệt chưa hỗ trợ mở toàn màn hình.");
    }
  }

  const choices = useMemo(
    () =>
      (slot === "monitor" ? monitors : catalog)
        .filter((product) => product.category === slot)
        .sort(
          (a, b) =>
            Number(b.stockOnHand > 0) - Number(a.stockOnHand > 0) ||
            Number(Boolean(a.manufacturerSource)) -
              Number(Boolean(b.manufacturerSource)) ||
            a.price - b.price ||
            vietnameseNames.compare(a.name, b.name),
        ),
    [slot, monitors, catalog],
  );
  const matches = useMemo(() => {
    const keyword = query.trim().toLocaleLowerCase("vi");
    return keyword
      ? choices.filter((product) =>
          `${product.name} ${product.brand}`
            .toLocaleLowerCase("vi")
            .includes(keyword),
        )
      : choices;
  }, [choices, query]);

  return (
    <div className="showroom-page">
      <div className="showroom-shell">
        <Breadcrumbs items={[{ label: "Build PC 3D" }]} />
        <header className="showroom-heading">
          <h1 className="showroom-kicker">PIXELCORE SHOWROOM</h1>
        </header>
        <div className="showroom-layout">
          <aside
            className="showroom-panel showroom-parts"
            data-mobile={tab === "parts"}
            aria-label="Chọn linh kiện"
          >
            <header>
              <h2>Linh kiện</h2>
              <span>
                {components.length}/{groups.length} đã chọn
              </span>
            </header>
            <div className="showroom-slots" aria-label="Nhóm linh kiện">
              {pickerGroups.map(([id, label, Icon]) => (
                <button
                  type="button"
                  key={id}
                  onClick={() => selectSlot(id)}
                  aria-pressed={slot === id}
                >
                  <Icon size={20} />
                  <span>{label}</span>
                  {(id === "monitor" ? monitor : parts[id]) && (
                    <Check className="showroom-slot-check" size={12} />
                  )}
                </button>
              ))}
            </div>
            <div className="showroom-picker" ref={picker}>
              <h3>
                Chọn {labels[slot].toLowerCase()}
                {catalogState === "ready" && (
                  <small> · {matches.length} lựa chọn</small>
                )}
              </h3>
              <label className="showroom-search">
                <Search size={17} />
                <input
                  placeholder="Tìm linh kiện"
                  aria-label="Tìm trong nhóm linh kiện"
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                />
              </label>
              {catalogState === "loading" && (
                <p role="status">Đang tải danh mục…</p>
              )}
              {catalogState === "failed" && (
                <p role="alert">
                  Chưa tải được danh mục.{" "}
                  <button
                    type="button"
                    onClick={() => setAttempt((n) => n + 1)}
                  >
                    Thử lại
                  </button>
                </p>
              )}
              {catalogState === "ready" && matches.length === 0 && (
                <p>Không tìm thấy sản phẩm trong nhóm này.</p>
              )}
              <ul className="showroom-products">
                {matches.map((part) => (
                  <li key={part.id}>
                    <button
                      type="button"
                      onClick={() => replace(part)}
                      disabled={addingBuild}
                      aria-pressed={
                        (slot === "monitor" ? monitor : parts[slot])?.id ===
                        part.id
                      }
                    >
                      <img
                        loading="lazy"
                        src={part.image}
                        alt=""
                        width="46"
                        height="46"
                      />
                      <span>
                        <strong>{part.name}</strong>
                        <small>
                          {partPrice(part)}
                          {!part.manufacturerSource && part.stockOnHand <= 0
                            ? " · Hết hàng"
                            : ""}
                        </small>
                      </span>
                      {(slot === "monitor" ? monitor : parts[slot])?.id ===
                        part.id && <Check size={15} />}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          </aside>

          <section
            className="showroom-panel showroom-view"
            ref={viewport}
            aria-label="Không gian 3D"
          >
            <header>
              <h2>
                <Box size={17} /> Không gian 3D
              </h2>
              <div className="showroom-segment">
                <button
                  type="button"
                  aria-pressed={!options.desk}
                  onClick={() => {
                    setView("perspective");
                    setOptions((p) => ({ ...p, desk: false }));
                    setCommand({ action: "setView", value: "perspective" });
                  }}
                >
                  Lắp ráp
                </button>
                <button
                  type="button"
                  aria-pressed={options.desk}
                  onClick={() => {
                    setView("perspective");
                    setOptions((p) => ({ ...p, desk: true, exploded: false }));
                    setCommand({ action: "setView", value: "perspective" });
                  }}
                >
                  Xem trước
                </button>
              </div>
            </header>
            <div className="showroom-stage" data-desk={options.desk}>
              <Suspense
                fallback={
                  <div className="showroom-scene-status" role="status">
                    Đang mở không gian 3D…
                  </div>
                }
              >
                <Scene
                  parts={parts}
                  monitor={monitor}
                  monitorPrompt={monitorPrompt}
                  settings={settings}
                  command={command}
                  onPick={pickFromScene}
                  capture={capture}
                  onAvailability={setSceneReady}
                />
              </Suspense>
              {!options.desk &&
                components.length === 0 &&
                catalogState === "ready" && (
                  <div className="showroom-empty">
                    <PackageOpen size={26} />
                    <p>Chọn linh kiện để bắt đầu</p>
                    <button type="button" onClick={openPresets}>
                      Xem cấu hình mẫu
                    </button>
                  </div>
                )}
              {options.desk && !monitor && sceneReady && (
                <button
                  type="button"
                  ref={monitorPrompt}
                  className="showroom-monitor-prompt"
                  onClick={chooseMonitor}
                >
                  <Monitor size={16} /> Chọn màn hình
                </button>
              )}
              <div className="showroom-stage-tools">
                <Tool
                  label="Phóng to"
                  icon={ZoomIn}
                  disabled={!sceneReady}
                  onClick={() => setCommand({ action: "zoom", value: 0.84 })}
                />
                <Tool
                  label="Thu nhỏ"
                  icon={ZoomOut}
                  disabled={!sceneReady}
                  onClick={() => setCommand({ action: "zoom", value: 1.2 })}
                />
                <Tool
                  label="Đặt lại góc nhìn"
                  icon={RotateCcw}
                  disabled={!sceneReady}
                  onClick={() => {
                    setView("perspective");
                    setCommand({ action: "setView", value: "perspective" });
                  }}
                />
                <Tool
                  label="Toàn màn hình"
                  icon={Maximize}
                  onClick={fullscreen}
                />
                <Tool
                  label="Chụp ảnh 3D"
                  icon={Camera}
                  disabled={!sceneReady}
                  onClick={() => {
                    capture.current?.((blob) => {
                      if (blob)
                        downloadShowroomFile(blob, "pixelcore-showroom.png");
                    });
                  }}
                />
              </div>
            </div>
            <div className="showroom-controls">
              <div className="showroom-segment">
                {[
                  ["perspective", "Toàn cảnh"],
                  ["front", options.desk ? "Chính diện" : "Mặt trước"],
                  ["side", "Góc bên"],
                ].map(([value, label]) => (
                  <button
                    type="button"
                    key={value}
                    aria-pressed={view === value}
                    disabled={!sceneReady}
                    onClick={() => {
                      setView(value);
                      setCommand({ action: "setView", value });
                    }}
                  >
                    {label}
                  </button>
                ))}
              </div>
              <div className="showroom-view-actions">
                <Tool
                  label="Tự xoay"
                  icon={RotateCcw}
                  pressed={options.rotate}
                  disabled={!sceneReady}
                  onClick={() => setFlag("rotate")}
                />
                <Tool
                  label="Hiện mặt kính"
                  icon={ScanLine}
                  pressed={options.glass}
                  disabled={!sceneReady}
                  onClick={() => setFlag("glass")}
                />
                <Tool
                  label="Tách linh kiện"
                  icon={Layers3}
                  pressed={options.exploded}
                  disabled={!sceneReady || options.desk}
                  onClick={() => setFlag("exploded")}
                />
                <Tool
                  label="Bật nguồn"
                  icon={Power}
                  pressed={options.power}
                  disabled={!sceneReady}
                  onClick={() => setFlag("power")}
                />
                <Tool
                  label="Tùy chỉnh 3D"
                  icon={SlidersHorizontal}
                  onClick={() => setSettingsOpen(true)}
                />
              </div>
            </div>
            <footer className="showroom-caption">
              {options.desk ? (
                <>
                  <span>
                    {monitor ? monitor.name : "Xem trước góc đặt máy"}
                  </span>
                  <button type="button" onClick={chooseMonitor}>
                    {monitor ? "Đổi màn hình" : "Khám phá màn hình"}{" "}
                    <ChevronRight size={14} />
                  </button>
                </>
              ) : (
                <>
                  <span>
                    Mô hình minh họa theo thông số và kích thước ước tính
                  </span>
                  <button
                    type="button"
                    disabled={!sceneReady || !components.length}
                    onClick={() => {
                      setOptions((p) => ({ ...p, exploded: false }));
                      setCommand({ action: "assemble" });
                    }}
                  >
                    Phát lắp ráp <ChevronRight size={14} />
                  </button>
                </>
              )}
            </footer>
          </section>

          <div
            className="showroom-mobile-tabs showroom-segment"
            aria-label="Bảng điều khiển"
          >
            <button
              type="button"
              aria-pressed={tab === "parts"}
              onClick={() => setTab("parts")}
            >
              Linh kiện · {components.length}/8
            </button>
            <button
              type="button"
              aria-pressed={tab === "summary"}
              onClick={() => setTab("summary")}
            >
              Cấu hình · {displayTotal}
            </button>
          </div>

          <aside
            className="showroom-panel showroom-summary"
            data-mobile={tab === "summary"}
            aria-label="Tổng quan cấu hình"
          >
            <header>
              <h2>Cấu hình của bạn</h2>
              <div className="showroom-history">
                <Tool
                  label="Hoàn tác"
                  icon={Undo2}
                  disabled={!history.past.length}
                  onClick={() => move(true)}
                />
                <Tool
                  label="Làm lại"
                  icon={Redo2}
                  disabled={!history.future.length}
                  onClick={() => move(false)}
                />
              </div>
            </header>
            <div className="showroom-summary-body">
              {missingSelection && (
                <p role="status">
                  Một số linh kiện đã lưu không còn trong danh mục.
                </p>
              )}
              <fieldset className="showroom-build-presets" ref={presetPicker}>
                <legend>Cấu hình mẫu</legend>
                <div>
                  {presets.map((preset) => (
                    <button
                      type="button"
                      key={preset.name}
                      disabled={
                        addingBuild ||
                        catalogState !== "ready" ||
                        !preset.available
                      }
                      aria-pressed={preset.slugs.every((slug) =>
                        history.current.includes(slug),
                      )}
                      onClick={() => selectPreset(preset)}
                    >
                      <strong>{preset.name}</strong>
                      <span>{preset.platform}</span>
                      {preset.unavailable && (
                        <small>Có món chưa thể đặt mua</small>
                      )}
                      {catalogState === "ready" && !preset.available && (
                        <small>Thiếu linh kiện trong danh mục</small>
                      )}
                    </button>
                  ))}
                </div>
              </fieldset>
              <ul className="showroom-selection">
                {pickerGroups.map(([id, label]) => {
                  const part = id === "monitor" ? monitor : parts[id];
                  return (
                    <li key={id}>
                      <div>
                        <button
                          type="button"
                          onClick={() => selectSlot(id)}
                          className="showroom-selection-label"
                        >
                          {label}
                        </button>
                        {part?.manufacturerSource ? (
                          <a
                            href={part.manufacturerSource}
                            target="_blank"
                            rel="noreferrer"
                            title="Xem thông số hãng"
                          >
                            {part.name}
                          </a>
                        ) : part ? (
                          <Link
                            to={`/products/${part.slug}`}
                            onClick={() =>
                              writeShowroomDraft(
                                draftStorage(),
                                scope,
                                shared,
                                history,
                              )
                            }
                          >
                            {part.name}
                          </Link>
                        ) : (
                          <span>
                            {id === "monitor" ? "Tùy chọn" : "Chưa chọn"}
                          </span>
                        )}
                      </div>
                      {part && (
                        <div className="showroom-selection-price">
                          <span>{partPrice(part)}</span>
                          <Tool
                            label={`Bỏ ${label}`}
                            icon={X}
                            onClick={() => update(slugsWithoutCategory(id))}
                          />
                        </div>
                      )}
                    </li>
                  );
                })}
              </ul>
              <div className="showroom-total">
                <span>
                  {referenceCount ? "Tạm tính món có giá" : "Tổng linh kiện"}
                </span>
                <strong>{displayTotal}</strong>
              </div>
              {referenceCount > 0 && (
                <p className="showroom-price-note">
                  {referenceCount} mẫu 3D để xem và thử lắp. Bấm tên linh kiện
                  để xem thông số hãng.
                </p>
              )}
              {current.some((part) => part.demoCatalog) && (
                <p className="showroom-price-note">
                  Cấu hình có sản phẩm dùng giá mẫu.
                </p>
              )}
              {blockedParts > 0 && (
                <p className="showroom-price-note">
                  Thay linh kiện chưa có giá hoặc hết hàng để thêm cả bộ vào
                  giỏ.
                </p>
              )}
              <details
                className="showroom-check"
                data-status={status}
                open={status === "incompatible" || undefined}
              >
                <summary>
                  {compatibilityDemo && key
                    ? "Đã bỏ qua kiểm tra xung đột"
                    : statusText[status]}
                </summary>
                {report?.conflict && <p>{report.conflict}</p>}
                {status === "unknown" && (
                  <p>
                    Chưa thấy xung đột. Hãy đối chiếu các thông số còn thiếu
                    dưới đây trước khi lắp.
                  </p>
                )}
                {status === "incomplete" && (
                  <p>
                    Còn thiếu{" "}
                    {groups
                      .filter(([id]) => !parts[id])
                      .map(([, label]) => label)
                      .join(", ")}
                    .
                  </p>
                )}
                {status === "warning" && <p>Có linh kiện chưa thể đặt mua.</p>}
                {status === "failed" && (
                  <button
                    type="button"
                    onClick={() => setAttempt((n) => n + 1)}
                  >
                    Kiểm tra lại
                  </button>
                )}
                {report?.checks.map((item) => (
                  <p key={item.label}>
                    <strong>{item.label}</strong>
                    {item.detail}
                  </p>
                ))}
              </details>
              {cartBlockedMessage && (
                <div
                  id="showroom-cart-status"
                  className="showroom-cart-status"
                  role="status"
                >
                  <p className="showroom-price-note">{cartBlockedMessage}</p>
                  {!cart.ready && (
                    <div className="showroom-secondary">
                      <button
                        type="button"
                        onClick={reconnectCart}
                        disabled={refreshingCart || addingBuild}
                      >
                        {refreshingCart
                          ? "Đang kết nối lại…"
                          : "Tải lại giỏ hàng"}
                      </button>
                    </div>
                  )}
                </div>
              )}
              <div className="showroom-summary-actions">
                <button
                  className="showroom-primary"
                  type="button"
                  onClick={goToCart}
                  aria-describedby={
                    cartBlockedMessage ? "showroom-cart-status" : undefined
                  }
                  disabled={
                    catalogState !== "ready" ||
                    addingBuild ||
                    refreshingCart ||
                    !canAddPack
                  }
                >
                  <ShoppingCart size={17} />
                  {addingBuild
                    ? "Đang thêm vào giỏ…"
                    : "Thêm bộ Custom PC vào giỏ"}
                </button>
                <Tool
                  label="Chia sẻ cấu hình"
                  icon={Share2}
                  disabled={catalogState !== "ready"}
                  onClick={share}
                />
              </div>
              <div className="showroom-secondary">
                <button
                  type="button"
                  disabled={!current.length}
                  onClick={exportParts}
                >
                  <Download size={14} aria-hidden="true" /> Tải cấu hình (.txt)
                </button>
                <button
                  type="button"
                  disabled={catalogState !== "ready" || addingBuild}
                  onClick={save}
                >
                  Lưu cấu hình
                </button>
                <button
                  type="button"
                  disabled={catalogState !== "ready" || addingBuild}
                  onClick={loadSaved}
                >
                  Tải bản đã lưu
                </button>
                <button
                  type="button"
                  disabled={!history.current.length}
                  onClick={() => update([])}
                >
                  Xóa cấu hình
                </button>
              </div>
              <p className="showroom-notice" role="status">
                {notice}
              </p>
              {notice.startsWith("Chưa thêm được") && (
                <Link className="showroom-cart-link" to="/cart">
                  Xem giỏ hàng
                </Link>
              )}
            </div>
          </aside>
        </div>
      </div>
      {settingsOpen && (
        <dialog
          ref={settingsDialog}
          className="showroom-settings"
          aria-labelledby="showroom-settings-title"
          onClose={() => setSettingsOpen(false)}
          onCancel={() => setSettingsOpen(false)}
        >
          <header>
            <h2 id="showroom-settings-title">Tùy chỉnh 3D</h2>
            <Tool
              icon={X}
              label="Đóng tùy chỉnh"
              onClick={() => settingsDialog.current.close()}
            />
          </header>
          <div className="showroom-settings-body">
            <label>
              Chất lượng
              <select
                value={options.quality}
                onChange={(e) =>
                  setOptions((p) => ({ ...p, quality: e.target.value }))
                }
              >
                <option value="low">Thấp</option>
                <option value="medium">Vừa</option>
                <option value="high">Cao</option>
              </select>
            </label>
            <fieldset>
              <legend>Ánh sáng RGB</legend>
              <div
                className="showroom-light-presets"
                aria-label="Màu đèn có sẵn"
              >
                {[
                  ["#77dfff", "Băng xanh"],
                  ["#ffbc82", "Hổ phách"],
                  ["#e8eeff", "Trắng lạnh"],
                  ["#e891c6", "Hồng"],
                ].map(([color, label]) => (
                  <button
                    type="button"
                    key={color}
                    style={{ "--preset-color": color }}
                    aria-pressed={rgb.mode === "static" && rgb.color === color}
                    onClick={() => {
                      setOptions((previous) => {
                        const style = {
                          ...(previous.rgb[rgbTarget] || previous.rgb.all),
                          mode: "static",
                          color,
                        };
                        return {
                          ...previous,
                          rgb:
                            rgbTarget === "all"
                              ? { all: style }
                              : { ...previous.rgb, [rgbTarget]: style },
                        };
                      });
                    }}
                  >
                    <span aria-hidden="true" />
                    {label}
                  </button>
                ))}
              </div>
              <label>
                Vùng đèn
                <select
                  value={rgbTarget}
                  onChange={(e) => setRgbTarget(e.target.value)}
                >
                  <option value="all">Toàn bộ</option>
                  <option value="case">Đèn vỏ máy</option>
                  <option value="ram">RAM RGB</option>
                  <option value="cooling">Tản nhiệt RGB</option>
                  <option value="vga">Card đồ họa RGB</option>
                </select>
              </label>
              <label>
                Hiệu ứng
                <select
                  value={rgb.mode}
                  onChange={(e) => changeRgb("mode", e.target.value)}
                >
                  <option value="static">Màu cố định</option>
                  <option value="breathing">Nhấp nhô</option>
                  <option value="rainbow">Cầu vồng</option>
                  <option value="cycle">Đổi màu</option>
                  <option value="wave">Dải sóng</option>
                  <option value="off">Tắt</option>
                </select>
              </label>
              <label>
                Màu đèn
                <input
                  type="color"
                  value={rgb.color}
                  onChange={(e) => changeRgb("color", e.target.value)}
                />
              </label>
              <label>
                Độ sáng
                <input
                  type="range"
                  value={rgb.brightness}
                  min="0"
                  max="1"
                  step=".05"
                  onChange={(e) =>
                    changeRgb("brightness", Number(e.target.value))
                  }
                />
              </label>
              <label>
                Tốc độ
                <input
                  type="range"
                  value={rgb.speed}
                  min=".2"
                  max="3"
                  step=".1"
                  onChange={(e) => changeRgb("speed", Number(e.target.value))}
                />
              </label>
            </fieldset>
            <fieldset>
              <legend>Hiện linh kiện</legend>
              <div className="showroom-visibility">
                {groups
                  .filter(([id]) => parts[id])
                  .map(([id, label]) => (
                    <label key={id}>
                      <input
                        type="checkbox"
                        checked={!options.hidden.includes(id)}
                        onChange={() =>
                          setOptions((p) => ({
                            ...p,
                            hidden: p.hidden.includes(id)
                              ? p.hidden.filter((item) => item !== id)
                              : [...p.hidden, id],
                          }))
                        }
                      />
                      {label}
                    </label>
                  ))}
              </div>
            </fieldset>
          </div>
        </dialog>
      )}
    </div>
  );
}
