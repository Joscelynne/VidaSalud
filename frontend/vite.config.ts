import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: {
    rolldownOptions: {
      output: {
        manualChunks(id) {
          if (id.includes('@azure/msal')) return 'msal-vendor';
          if (id.includes('node_modules/react-dom') || id.includes('node_modules/react/') || id.includes('react-router')) {
            return 'react-vendor';
          }
          if (id.includes('node_modules/axios') || id.includes('lucide-react')) {
            return 'ui-vendor';
          }
        },
      },
    },
  },
})

