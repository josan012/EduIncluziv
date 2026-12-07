import { useTranslation } from "react-i18next"

import { PageContainer, PageHeader } from "@/shared/components"
import { Badge } from "@/shared/ui/badge"
import { Card, CardContent } from "@/shared/ui/card"
export function HomePage() {
  const { t } = useTranslation("common")
  return (
    <PageContainer>
      <PageHeader
        title={t("pages.home.title")}
        description={t("pages.home.description")}
      />
      <Card className="shadow-panel max-w-3xl">
        <CardContent className="space-y-3 p-6">
          <Badge variant="secondary">{t("pages.home.status")}</Badge>
          <p className="text-muted-foreground leading-7">
            {t("pages.home.detail")}
          </p>
        </CardContent>
      </Card>
    </PageContainer>
  )
}
