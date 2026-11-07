import {CodeDataI} from '../../shared/CodeView';

export const SAMPLE_CODE_WORKFLOW: CodeDataI = {
    language: 'javascript',
    name: 'sample-workflow.js',
    source: `({
    name: "sample-workflow",
    version: "1",
    workflows: [
        {
            name: "orders",
            label: "Orders",
            tasks: [
                {
                    name: "fetch-order",
                    connections: [{componentName: "httpClient", name: "orders-api"}],
                    perform: function (context) {
                        return context.component.httpClient.get(
                            {uri: "https://api.example.com/orders/" + context.input().orderId},
                            "orders-api");
                    }
                },
                {
                    name: "enrich",
                    type: "parallel",
                    tasks: [
                        {name: "fetch-customer", perform: (context) => context.input("fetch-order").body.customer},
                        {name: "fetch-inventory", perform: (context) => context.input("fetch-order").body.items}
                    ]
                }
            ]
        }
    ]
})
`,
};
