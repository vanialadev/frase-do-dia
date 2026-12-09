export const CATEGORIES = [
  { id: 'BOM_DIA', name: 'Bom dia', premium: false },
  { id: 'MOTIVACAO', name: 'Motivação', premium: false },
  { id: 'REFLEXAO', name: 'Reflexão', premium: false },
  { id: 'GRATIDAO', name: 'Gratidão', premium: false },
  { id: 'PROVERBIO', name: 'Provérbios', premium: false },
  { id: 'BOA_NOITE', name: 'Boa noite', premium: false },
  { id: 'FOCO', name: 'Foco no trabalho', premium: true },
  { id: 'AUTOESTIMA', name: 'Autoestima', premium: true },
  { id: 'CALMA', name: 'Calma e ansiedade', premium: true },
];

export const PERIODS = ['MORNING', 'AFTERNOON', 'NIGHT'];

export const LIMITS = { free: 3, premium: 10 };

// Frases próprias: limite por plano e tamanho máximo do texto.
export const CUSTOM = { free: 10, premium: 500, maxLength: 280 };
export const CUSTOM_MODES = ['MIXED', 'ONLY_MINE'];

// Os mesmos ids precisam existir na App Store e no Google Play.
export const PRODUCTS = ['premium_monthly', 'premium_semiannual', 'premium_yearly'];

export const APP_ID = 'app.phrases.daily';
