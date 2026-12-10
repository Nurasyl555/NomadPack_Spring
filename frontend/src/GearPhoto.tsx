import {
  Backpack,
  Tent,
  Bed,
  Shirt,
  Compass,
  CookingPot,
  Cross,
  Package,
} from "lucide-react";
const photos: Record<string, string> = {
  "Палатка штормовая": "storm",
  "Палатка треккинговая": "trek",
  "Спальник пуховый": "down",
  "Зимний спальник": "winter",
  "Спальник летний": "summer",
  "Куртка мембранная": "jacket",
  "Варежки утеплённые": "mittens",
  "Фонарь налобный": "lamp",
  Навигатор: "gps",
  "Котелок походный": "pot",
  "Горелка газовая": "stove",
  "Аптечка герметичная": "aid",
  "Рюкзак экспедиционный": "pack",
};
export function CategoryIcon({ category }: { category?: string }) {
  const icons: Record<string, typeof Tent> = {
    TENT: Tent,
    SLEEPING_BAG: Bed,
    CLOTHING: Shirt,
    GADGET: Compass,
    KITCHEN: CookingPot,
    FIRST_AID: Cross,
    BACKPACK: Backpack,
  };
  const Icon = icons[category ?? ""] ?? Package;
  return <Icon aria-hidden="true" size={20} />;
}
export function GearPhoto({
  name,
  category,
  small = false,
}: {
  name: string;
  category?: string;
  small?: boolean;
}) {
  const key = photos[name.replace(/\s+\d+$/, "").trim()];
  return (
    <span className={"gear-photo " + (small ? "thumb" : "")}>
      {key ? (
        <img src={"/gear/" + key + ".webp"} alt={name} loading="lazy" />
      ) : (
        <CategoryIcon category={category} />
      )}
    </span>
  );
}
