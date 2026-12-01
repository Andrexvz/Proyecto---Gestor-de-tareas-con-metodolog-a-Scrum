/** Legacy evaluator: SMTP transport is intentionally unavailable. Use the Spring backend. */
export interface EmailServiceStatus { configured: boolean; host: string; port: number; from: string; }
export function getEmailServiceStatus(): EmailServiceStatus {
  return { configured: false, host: 'unconfigured', port: 587, from: 'noreply@velocity.dev' };
}
export async function sendPasswordResetEmail(_email: string, _token: string): Promise<{ sent: boolean; message: string }> {
  return { sent: false, message: 'La recuperacion requiere un proveedor de correo en el backend principal.' };
}
