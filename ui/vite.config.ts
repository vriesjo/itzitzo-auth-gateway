import {UserConfigFn} from 'vite';
import {overrideVaadinConfig} from './vite.generated';
import tailwindcss from '@tailwindcss/vite';

const customConfig: UserConfigFn = (env) => ({
    plugins: [
        tailwindcss(),
    ],
    server: {
        proxy: {
            // 1. The Hilla API calls
            '/connect': 'http://localhost:7070',
            // 2. The internal Hilla/Vaadin engine signals
            '/HILLA': 'http://localhost:7070',
            // // 3. THE FIX: The dev-mode login and tools
            // '/dev-login': 'http://localhost:7070',
            // '/vaadin-dev': {
            //     target: 'http://localhost:7070',
            //     ws: true // WebSocket is required for Copilot/Dev tools
            // }
            // Flow needs these two specifically for the heartbeat and push
            // '/VAADIN': {
            //     target: 'http://localhost:7070',
            //     ws: true
            // },
            // // This handles the real-time communication channel
            // '/vaadinServlet': {
            //     target: 'http://localhost:7070',
            //     ws: true
            // }
        }
    }
})

export default overrideVaadinConfig(customConfig);
