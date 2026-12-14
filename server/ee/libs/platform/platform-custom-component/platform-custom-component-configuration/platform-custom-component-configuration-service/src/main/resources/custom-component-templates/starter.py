import types


def my_action(input, connection, context):
    # context.log("info", "myAction invoked")
    #
    # response = context.http({
    #     "method": "GET",
    #     "url": "https://api.example.com/items",
    #     "headers": {"Authorization": "Bearer " + connection["accessToken"]}
    # })
    #
    # return response["body"]

    return input


types.SimpleNamespace(
    name="__NAME__",
    title="__NAME__",
    version=1,
    description="A custom component.",
    # connection={
    #     "baseUri": "https://api.example.com",
    #     "authorizations": [
    #         {"type": "BEARER_TOKEN"}
    #     ],
    #     "properties": [
    #         {"name": "accessToken", "type": "STRING", "label": "Access Token", "required": True}
    #     ]
    # },
    actions=[
        {
            "name": "myAction",
            "title": "My Action",
            "description": "An example action.",
            "properties": [
                {"name": "input", "type": "STRING", "label": "Input", "required": False}
            ],
            "perform": my_action
        }
    ]
)
