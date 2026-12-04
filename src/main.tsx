import {createRoot} from 'react-dom/client';
import App from './App.tsx';
import './index.css';

const googleFontsLink = document.getElementById('google-fonts-css') as HTMLLinkElement | null;
if (googleFontsLink) {
  googleFontsLink.media = 'all';
}

createRoot(document.getElementById('root')!).render(<App />);
