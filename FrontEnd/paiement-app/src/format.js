const number = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });

export function money(value) {
  return `${number.format(value)} DT`;
}
