export function SpotLogo({ size = 28 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 108 108"
      fill="none"
      aria-hidden="true"
      className="shrink-0"
    >
      <rect width="108" height="108" rx="26" fill="#121215" />
      <rect x="2" y="2" width="104" height="104" rx="24" stroke="#2A2A30" strokeWidth="2.5" />
      <rect x="16" y="35" width="76" height="38" rx="19" fill="#000000" stroke="#3A3A42" strokeWidth="2.5" />
      <circle cx="37" cy="54" r="9" fill="#E07A3A" />
      <circle cx="56" cy="54" r="6" fill="#000000" stroke="#52525B" strokeWidth="2" />
      <rect x="70" y="47.5" width="4.5" height="13" rx="2.25" fill="#2EA067" />
      <rect x="77.5" y="51" width="4.5" height="6" rx="2.25" fill="#3B82F6" />
    </svg>
  );
}
