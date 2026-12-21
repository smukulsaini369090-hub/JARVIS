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
        strokeWidth="1.4"
      />
      <path
        d="M18 8 A10 10 0 1 1 9.34 13"
        stroke="var(--aurora-blue)"
        strokeWidth="1.85"
        strokeLinecap="round"
      />
      <circle
        cx="18"
        cy="18"
        r="4.1"
        fill="var(--accent-link)"
      />
      <path
        d="M18 4.6V8.2M18 27.8V31.4M4.6 18H8.2M27.8 18H31.4"
        stroke="var(--text-primary)"
        strokeWidth="1.5"
        strokeLinecap="round"
      />
    </svg>
  );
}
