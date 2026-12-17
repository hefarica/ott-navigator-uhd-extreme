"""Escena y escalas del ZIP del usuario con parámetros de la ruta de contorno."""
from mesa import *
sys.path.insert(0,'recibido/scripts')
from bench import evaluate
from score import ANCHORS,row
from scenes import football,degrade
from metrics import region_masks,luma,edge_slope
from glrun import to_bytes
def convert(v):
 h,w=v.shape[:2]
 return np.frombuffer(to_bytes(v),'u1').reshape(h,w,4)[:,:,:3]
