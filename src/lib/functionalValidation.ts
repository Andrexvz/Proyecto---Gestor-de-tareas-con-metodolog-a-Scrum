// Mirrors existing ProjectRequest and ImpedimentResolveRequest constraints.
export function validateProjectFields(name: string, code: string): string | null {
  if (name.trim().length < 3 || name.trim().length > 150) return 'El nombre debe tener entre 3 y 150 caracteres';
  if (!/^[A-Z0-9_-]{2,20}$/.test(code.trim())) return 'El código es obligatorio: 2 a 20 caracteres (A-Z, 0-9, guion o guion bajo)';
  return null;
}
export function validateResolutionComment(comment: string): string | null {
  const length = comment.trim().length;
  return length < 3 || length > 500 ? 'El comentario de resolución es obligatorio y debe tener entre 3 y 500 caracteres' : null;
}
