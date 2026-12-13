({
    name: "__NAME__",
    title: "__TITLE__",
    version: __VERSION__,
    description: "A custom component.",
    // connection: {
    //     baseUri: "https://api.example.com",
    //     authorizations: [
    //         {type: "BEARER_TOKEN"}
    //     ],
    //     properties: [
    //         {name: "accessToken", type: "STRING", label: "Access Token", required: true}
    //     ]
    // },
    actions: [
        {
            name: "myAction",
            title: "My Action",
            description: "An example action.",
            properties: [
                {name: "input", type: "STRING", label: "Input", required: false}
            ],
            perform: function (input, connection, context) {
                // context.log("info", "myAction invoked");
                //
                // const response = context.http({
                //     method: "GET",
                //     url: "https://api.example.com/items",
                //     headers: {"Authorization": "Bearer " + connection.accessToken}
                // });
                //
                // return response.body;

                return input;
            }
        }
    ]
})
