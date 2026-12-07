import { Search, X } from "lucide-react"
import { useTranslation } from "react-i18next"

import { Button } from "@/shared/ui/button"
import { Input } from "@/shared/ui/input"
export function SearchInput({
  value,
  onChange,
  label,
  placeholder,
}: {
  value: string
  onChange: (value: string) => void
  label?: string
  placeholder?: string
}) {
  const { t } = useTranslation("common")
  return (
    <div className="relative w-full sm:max-w-sm">
      <Search
        aria-hidden="true"
        className="text-muted-foreground absolute top-1/2 left-3 size-4 -translate-y-1/2"
      />
      <Input
        className="pr-9 pl-9"
        type="search"
        aria-label={label ?? t("forms.searchLabel")}
        placeholder={placeholder ?? t("forms.searchPlaceholder")}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      {value && (
        <Button
          type="button"
          variant="ghost"
          size="icon"
          className="absolute top-1/2 right-1 size-7 -translate-y-1/2"
          aria-label={t("controls.clearSearch")}
          onClick={() => onChange("")}
        >
          <X aria-hidden="true" className="size-4" />
        </Button>
      )}
    </div>
  )
}
