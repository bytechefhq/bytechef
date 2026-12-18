import {CodeDataI} from '../../shared/CodeView';

export const SAMPLE_CUSTOM_COMPONENT: CodeDataI = {
    language: 'javascript',
    name: 'example.js',
    source: `({
    name: "example",
    title: "Example",
    version: 1,
    connection: {
        baseUri: "https://api.example.com",
        authorizations: [{type: "BEARER_TOKEN"}]
    },
    actions: [
        {
            name: "getItem",
            title: "Get Item",
            properties: [{name: "itemId", type: "STRING", label: "Item ID", required: true}],
            output: {type: "OBJECT", properties: [{name: "id", type: "STRING"}]},
            perform: function (inputParameters, connectionParameters, context) {
                return context.http.get("/items/" + inputParameters.itemId);
            }
        }
    ]
})
`,
};
