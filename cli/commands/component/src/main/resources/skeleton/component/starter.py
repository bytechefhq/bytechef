import types


def perform_my_action(input, connection, context):
    return input


types.SimpleNamespace(
    name="__NAME__",
    title="__TITLE__",
    version=__VERSION__,
    description="A custom component.",
    actions=[
        {
            "name": "myAction",
            "title": "My Action",
            "description": "An example action.",
            "properties": [{"name": "input", "type": "STRING", "label": "Input", "required": False}],
            "perform": perform_my_action,
        }
    ],
)
