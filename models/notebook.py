from dataclasses import dataclass


@dataclass
class Notebook:
    id: int
    user_id: int
    name: str
