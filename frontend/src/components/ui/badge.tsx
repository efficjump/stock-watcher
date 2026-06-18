import { cva, type VariantProps } from 'class-variance-authority';
import type { HTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const badgeVariants = cva(
  'inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold transition-colors',
  {
    variants: {
      variant: {
        default: 'border-transparent bg-[var(--brand-primary)] text-white',
        secondary: 'border-[var(--line)] bg-[var(--surface-muted)] text-[var(--muted-strong)]',
        positive: 'border-[var(--green-border)] bg-[var(--green-soft)] text-[var(--green)]',
        warning: 'border-[var(--amber-border)] bg-[var(--amber-soft)] text-[#8a5200]',
        danger: 'border-[var(--red-border)] bg-[var(--red-soft)] text-[var(--red)]',
      },
    },
    defaultVariants: {
      variant: 'default',
    },
  },
);

export interface BadgeProps
  extends HTMLAttributes<HTMLDivElement>,
    VariantProps<typeof badgeVariants> {}

export function Badge({ className, variant, ...props }: BadgeProps) {
  return <div className={cn(badgeVariants({ variant, className }))} {...props} />;
}
