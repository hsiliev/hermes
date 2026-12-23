import torch
from model import Net, to_tensor

def load_solver(path):
    ck = torch.load(path, map_location="cpu")
    alphabet = ck["alphabet"]
    net = Net(len(alphabet)); net.load_state_dict(ck["state"]); net.eval()
    def solve(png: bytes) -> str:
        with torch.no_grad():
            idx = net(to_tensor(png)[None]).argmax(-1)[0]
        return "".join(alphabet[i] for i in idx)
    return solve
