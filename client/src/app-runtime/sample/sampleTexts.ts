import {createRandom, pickInteger, shuffle} from './randomNumbers';

interface TextRequestI {
    index: number;
    name: string;
    seed: string;
    topic: string;
}

interface TextRuleI {
    createText: (request: TextRequestI) => string;
    pattern: RegExp;
}

const CATEGORIES = ['general', 'hardware', 'software', 'services', 'travel', 'training'];
const CITIES = [
    'Zagreb',
    'Berlin',
    'Vienna',
    'Paris',
    'Madrid',
    'Lisbon',
    'Dublin',
    'Oslo',
    'Prague',
    'Rome',
    'Warsaw',
    'Helsinki',
];
const COLORS = ['blue', 'green', 'red', 'yellow', 'black', 'white'];
const COMPANIES = [
    'Northwind Studio',
    'Blue Harbor Foods',
    'Maple Street Books',
    'Summit Cycling',
    'Lakeside Dental',
    'Orchard Travel',
    'Cedar Furniture',
    'Silverline Logistics',
    'Bright Garden',
    'Old Mill Bakery',
    'Riverside Print',
    'Granite Works',
];
const COUNTRIES = [
    'Croatia',
    'Germany',
    'Austria',
    'France',
    'Spain',
    'Portugal',
    'Ireland',
    'Norway',
    'Czechia',
    'Italy',
    'Poland',
    'Finland',
];
const CURRENCIES = ['EUR', 'USD', 'GBP'];
const DEPARTMENTS = ['Sales', 'Support', 'Finance', 'Marketing', 'Operations', 'Engineering'];
const PEOPLE = [
    ['Ana', 'Novak'],
    ['Liam', 'Walker'],
    ['Mia', 'Schmidt'],
    ['Noah', 'Dubois'],
    ['Sofia', 'Garcia'],
    ['Lucas', 'Silva'],
    ['Emma', 'Byrne'],
    ['Jonas', 'Berg'],
    ['Eva', 'Dvorak'],
    ['Marco', 'Rossi'],
    ['Julia', 'Kowalska'],
    ['Oskar', 'Virtanen'],
];
const PRIORITIES = ['low', 'medium', 'high'];
const PRODUCTS = [
    'Desk lamp',
    'Office chair',
    'Notebook',
    'Wireless mouse',
    'Monitor stand',
    'Coffee machine',
    'Headphones',
    'Whiteboard',
    'Keyboard',
    'Backpack',
    'Water bottle',
    'Phone holder',
];
const SENTENCES = [
    'Please check this before the end of the week.',
    'Everything went as planned.',
    'Waiting for an answer from the supplier.',
    'The details are in the last message.',
    'This needs a short call to decide.',
    'A second person should take a look.',
    'The first version is ready to try.',
    'No changes since the last update.',
    'Two open questions are left.',
    'Delivered earlier than expected.',
    'Keep this together with the other requests.',
    'This is sample text.',
];
const STATUSES = ['open', 'in progress', 'done'];
const STREETS = ['Main Street', 'Park Avenue', 'Station Road', 'Garden Lane', 'River Street', 'Hill Road'];
const TITLES = [
    'Update the price list',
    'Prepare the monthly report',
    'Order new chairs',
    'Plan the team meeting',
    'Review the contract',
    'Call the supplier',
    'Translate the brochure',
    'Renew the insurance',
    'Repair the front door',
    'Welcome the new colleague',
    'Check the inventory',
    'Book the trade fair',
];

const COMPANY_PATTERN = /company|companies|supplier|vendor|organi[sz]ation|brand|partner|account/;
const PRODUCT_PATTERN = /product|item|article|inventory|stock|equipment|asset|device/;
const TITLE_PATTERN = /task|request|ticket|project|issue|order|event|meeting|todo|workflow/;

const TEXT_RULES: TextRuleI[] = [
    {createText: (request) => createEmail(request), pattern: /e?mail|login/},
    {createText: ({index}) => `+1 555 01${toTwoDigits(index + 10)}`, pattern: /phone|mobile|fax/},
    {createText: ({index}) => `https://example.com/${index + 1}`, pattern: /url|website|webpage|homepage|link/},
    {createText: (request) => findPerson(request)[0], pattern: /first_?name|given_?name/},
    {createText: (request) => findPerson(request)[1], pattern: /last_?name|family_?name|surname/},
    {createText: (request) => pickUnique(CITIES, request), pattern: /city|town|location/},
    {createText: (request) => pickUnique(COUNTRIES, request), pattern: /country|region/},
    {createText: (request) => createAddress(request), pattern: /address|street/},
    {createText: ({index}) => String(10_000 + index * 137), pattern: /zip|postal|postcode/},
    {createText: (request) => pickRepeated(STATUSES, request), pattern: /status|stage|state|phase/},
    {createText: (request) => pickRepeated(PRIORITIES, request), pattern: /priority|severity|urgency/},
    {createText: (request) => pickRepeated(CURRENCIES, request), pattern: /currency/},
    {createText: (request) => pickRepeated(COLORS, request), pattern: /colou?r/},
    {createText: (request) => pickRepeated(DEPARTMENTS, request), pattern: /department|team/},
    {createText: (request) => pickRepeated(CATEGORIES, request), pattern: /category|type|kind|group|tag/},
    {
        createText: (request) => pickUnique(SENTENCES, request),
        pattern: /description|note|comment|message|text|body|content|summary|reason|details|answer|feedback|remark/,
    },
    {createText: (request) => pickUnique(COMPANIES, request), pattern: /company|supplier|vendor|organi[sz]ation|brand/},
    {
        createText: ({index, name}) => `${name.slice(0, 2).toUpperCase()}-${1001 + index}`,
        pattern: /code|sku|number|reference|serial|invoice|barcode/,
    },
    {createText: (request) => pickUnique(TITLES, request), pattern: /title|subject|task|project|topic|headline/},
    {createText: (request) => pickUnique(PRODUCTS, request), pattern: /product|item|article|equipment|device/},
    {
        createText: (request) => findPerson(request).join(' '),
        pattern:
            /assignee|owner|author|person|user|manager|contact|employee|customer|client|member|guest|_by$|(created|updated|approved|requested|assigned)by$/,
    },
    {createText: (request) => createName(request), pattern: /name|label/},
];

export function createSampleText(request: TextRequestI): string {
    const name = request.name.toLowerCase();

    const rule = TEXT_RULES.find(({pattern}) => pattern.test(name));

    return rule ? rule.createText({...request, name}) : `${toTitle(request.name)} ${request.index + 1}`;
}

function createAddress(request: TextRequestI) {
    const random = createRandom(request.seed, request.name, request.index);

    return `${pickInteger(random, 1, 120)} ${STREETS[request.index % STREETS.length]}`;
}

function createEmail(request: TextRequestI) {
    const [firstName, lastName] = findPerson(request);

    return `${firstName}.${lastName}@example.com`.toLowerCase();
}

function createName(request: TextRequestI) {
    const topic = request.topic.toLowerCase();

    if (COMPANY_PATTERN.test(topic)) {
        return pickUnique(COMPANIES, request);
    }

    if (PRODUCT_PATTERN.test(topic)) {
        return pickUnique(PRODUCTS, request);
    }

    return TITLE_PATTERN.test(topic) ? pickUnique(TITLES, request) : findPerson(request).join(' ');
}

function findPerson({index, seed}: TextRequestI) {
    const people = shuffle(PEOPLE, createRandom(seed, 'people'));

    return people[index % people.length];
}

function pickRepeated(texts: string[], {index, name, seed}: TextRequestI) {
    const random = createRandom(seed, name, index);

    return texts[index < texts.length ? index : pickInteger(random, 0, texts.length - 1)];
}

function pickUnique(texts: string[], {index, name, seed}: TextRequestI) {
    const shuffledTexts = shuffle(texts, createRandom(seed, name));

    const text = shuffledTexts[index % shuffledTexts.length];

    return index < shuffledTexts.length ? text : `${text} ${Math.floor(index / shuffledTexts.length) + 1}`;
}

function toTitle(name: string) {
    const words = name
        .replace(/([a-z\d])([A-Z])/g, '$1 $2')
        .replace(/[^\p{L}\p{N}]+/gu, ' ')
        .trim();

    return words ? words.charAt(0).toUpperCase() + words.slice(1).toLowerCase() : 'Text';
}

function toTwoDigits(value: number) {
    return String(value % 100).padStart(2, '0');
}
