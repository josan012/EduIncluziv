import { cn } from "cn"
import { Slot } from "radix-ui"
import * as React from "react"

import type { ButtonVariantProps } from "@/shared/ui/buttonVariants"
import { buttonVariants } from "@/shared/ui/buttonVariants"

function Button({
  className,
  variant = "default",
  size = "default",
  asChild = false,
  ...props
}: React.ComponentProps<"button"> &
  ButtonVariantProps & { asChild?: boolean }) {
  const Comp = asChild ? Slot.Root : "button"

  return (
    <Comp
      data-slot="button"
      data-variant={variant}
      data-size={size}
      className={cn(buttonVariants({ variant, size, className }))}
      {...props}
    />
  )
}

export { Button }
