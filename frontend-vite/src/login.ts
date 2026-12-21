import {createApp} from 'vue';
import App from './LoginApp.vue';
import PrimeVue from 'primevue/config';
import './index.css';
import 'primeicons/primeicons.css';
import {RefReportColorPreset} from '@/utils/colors';

const app = createApp(App);
app.use(PrimeVue, {
    theme: {
        preset: RefReportColorPreset,
        darkModeSelector: 'system'
    }
});

app.mount('#app');
