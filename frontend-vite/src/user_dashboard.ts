import {createApp} from 'vue'
import App from './UserDashboard.vue'
import PrimeVue from 'primevue/config';
import Card from "primevue/card";
import Button from "primevue/button";
import Listbox from "primevue/listbox";
import InputText from "primevue/inputtext";
import SelectButton from "primevue/selectbutton";
import Dropdown from "primevue/dropdown";
import './index.css';
import 'primeicons/primeicons.css';
import InputNumber from "primevue/inputnumber";
import Checkbox from "primevue/checkbox";
import Dialog from "primevue/dialog";
import Toolbar from "primevue/toolbar";
import VueFeather from 'vue-feather';
import Textarea from "primevue/textarea";
import SplitButton from 'primevue/splitbutton';

// @ts-ignore
import {Vue3Mq} from "vue3-mq";
import Tooltip from "primevue/tooltip";
import {createPinia} from "pinia";
import Message from "primevue/message";
import Password from "primevue/password";
import {createRouter, createWebHashHistory} from "vue-router";
import {routes} from "@/router/dashboard_router";
import DataTable from "primevue/datatable";
import Column from "primevue/column";
import Row from "primevue/row";
import ConfirmDialog from "primevue/confirmdialog";
import ConfirmationService from "primevue/confirmationservice";
import Toast from "primevue/toast";
import ToastService from "primevue/toastservice";
import Tag from "primevue/tag";
import Paginator from "primevue/paginator";
import Divider from 'primevue/divider';
import MultiSelect from "primevue/multiselect";
import Accordion from "primevue/accordion";
import AccordionTab from "primevue/accordiontab";
import IconField from "primevue/iconfield";
import InputIcon from "primevue/inputicon";
import {createI18n} from "vue-i18n";
import {messages} from "@/i18n/edit_report/edit_report_i18n";
import {RefReportColorPreset} from "@/utils/colors";
import {DatePicker} from "primevue";
import AccordionPanel from "primevue/accordionpanel";
import AccordionHeader from "primevue/accordionheader";
import AccordionContent from "primevue/accordioncontent";
import Select from "primevue/select";
import FloatLabel from "primevue/floatlabel";


const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages
})
const router = createRouter({
    history: createWebHashHistory(),
    routes: routes
})
const app = createApp(App);
app.use(PrimeVue, {
    theme: {
        preset: RefReportColorPreset,
        // follow the OS setting; Tailwind's dark: variant uses the same media query
        darkModeSelector: "system"
    }
});
app.use(router)
app.use(Vue3Mq);
app.use(i18n)
app.use(ConfirmationService)
app.use(ToastService)
app.component('Toast', Toast)
app.component('Tag', Tag)
app.component('Card',Card)
app.component('Button',Button)
app.component('Listbox',Listbox)
app.component('InputText',InputText)
app.component('IconField',IconField)
app.component('InputIcon',InputIcon)

app.component('Password', Password)
app.component('SelectButton',SelectButton)
app.component('Select',Select)
app.component('DatePicker',DatePicker)
app.component('FloatLabel',FloatLabel)
app.component('InputNumber',InputNumber)
app.component('Checkbox',Checkbox)
app.component('Dialog',Dialog)
app.component('ConfirmDialog',ConfirmDialog)
app.component('SplitButton',SplitButton)
app.component('Toolbar',Toolbar)
app.component('Textarea', Textarea)
app.component('Message', Message)
app.directive('tooltip', Tooltip)
app.component('DataTable',DataTable)
app.component('Column',Column)
app.component('Row',Row)
app.component('Paginator', Paginator)
app.component('Divider', Divider)
app.component('MultiSelect', MultiSelect)
app.component('Accordion', Accordion)
app.component('Accordion', Accordion)
app.component('AccordionPanel', AccordionPanel)
app.component('AccordionHeader', AccordionHeader)
app.component('AccordionContent', AccordionContent)
app.component(VueFeather.name!,VueFeather)
const pinia = createPinia()
app.use(pinia)

app.mount('#app')
