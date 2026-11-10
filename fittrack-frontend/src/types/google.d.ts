export interface GoogleCredential { credential?: string }
export interface GoogleIdentity {
  initialize(config: { client_id: string; callback: (response: GoogleCredential) => void; auto_select: boolean; ux_mode: 'popup' }): void
  renderButton(element: HTMLElement, options: { type: 'standard'; theme: 'outline'; size: 'large'; text: 'continue_with'; locale: string; width: number; click_listener: () => void }): void
}
declare global { interface Window { google?: { accounts: { id: GoogleIdentity } } } }
