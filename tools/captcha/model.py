import io, numpy as np, torch, torch.nn as nn
from PIL import Image

H, W, LEN = 32, 64, 4

def pixels_to_tensor(gray: np.ndarray) -> torch.Tensor:
    img = Image.fromarray(gray).resize((W, H), Image.BILINEAR)
    return torch.from_numpy(np.asarray(img, dtype=np.float32) / 255.0)[None]  # 1xHxW

def to_tensor(png: bytes) -> torch.Tensor:
    return pixels_to_tensor(np.asarray(Image.open(io.BytesIO(png)).convert("L"), dtype=np.uint8))

class Net(nn.Module):
    """Small CNN, one softmax head per character position (the captcha is always 4 characters)."""
    def __init__(self, n_classes):
        super().__init__()
        def block(i, o): return nn.Sequential(nn.Conv2d(i, o, 3, padding=1), nn.BatchNorm2d(o), nn.ReLU(), nn.MaxPool2d(2))
        self.features = nn.Sequential(block(1, 32), block(32, 64), block(64, 128))  # -> 128 x 4 x 8
        self.drop = nn.Dropout(0.4)
        self.heads = nn.Linear(128 * 4 * 8, LEN * n_classes)
        self.n = n_classes
    def forward(self, x):
        return self.heads(self.drop(self.features(x).flatten(1))).view(-1, LEN, self.n)
