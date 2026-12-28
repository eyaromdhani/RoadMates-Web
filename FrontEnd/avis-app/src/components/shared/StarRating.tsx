interface StarRatingInputProps {
  value: number;
  onChange: (rating: number) => void;
  disabled?: boolean;
  label?: string;
}

export function StarRatingInput({
  value,
  onChange,
  disabled = false,
  label = 'Note sur 5',
}: StarRatingInputProps) {
  return (
    <div className="stars" role="radiogroup" aria-label={label}>
      {[1, 2, 3, 4, 5].map((star) => (
        <button
          key={star}
          type="button"
          role="radio"
          aria-checked={value === star}
          aria-label={`${star} étoile${star > 1 ? 's' : ''}`}
          className={`star-btn ${star <= value ? 'filled' : ''}`}
          disabled={disabled}
          onClick={() => onChange(star)}
        >
          <i className={`ti ${star <= value ? 'ti-star-filled' : 'ti-star'}`} />
        </button>
      ))}
      <span className="muted" style={{ marginLeft: 6 }}>{value}/5</span>
    </div>
  );
}

export function StarDisplay({ value }: { value: number }) {
  const rounded = Math.round(value);
  return (
    <span className="stars" aria-label={`Note ${value.toFixed(1)} sur 5`}>
      {[1, 2, 3, 4, 5].map((star) => (
        <i
          key={star}
          className={`ti ${star <= rounded ? 'ti-star-filled star-icon' : 'ti-star star-icon muted'}`}
        />
      ))}
    </span>
  );
}
