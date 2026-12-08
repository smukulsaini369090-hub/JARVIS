interface JarvisMarkProps {
  className?: string;
}

export function JarvisMark({ className = "h-7 w-7" }: JarvisMarkProps) {
  return (
    <svg
      viewBox="0 0 36 36"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      className={className}
      aria-hidden="true"
    >
      <rect
        x="1.5"
        y="1.5"
        width="33"
        height="33"
        rx="10"
        fill="var(--bg-elevated)"
        stroke="var(--border-accent)"
        strokeWidth="1.5"
      />
      <circle
        cx="18"
        cy="18"
        r="10"
        stroke="var(--accent-primary)"
        strokeWidth="1.75"
        strokeDasharray="44 12"
      />
      <circle
        cx="18"
        cy="18"
        r="4.25"
        fill="var(--accent-primary)"
      />
      <path
        d="M18 4.5V8M18 28V31.5M4.5 18H8M28 18H31.5"
        stroke="var(--text-secondary)"
        strokeWidth="1.5"
        strokeLinecap="round"
      />
    </svg>
  );
}
