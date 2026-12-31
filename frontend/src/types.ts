export type User = { id: number; username: string; roles: string[] };
export type Product = {
  productId: number;
  productName: string;
  description: string;
  image: string;
  quantity: number;
  price: number;
  specialPrice: number;
  discount: number;
};
export type Category = { categoryId: number; categoryName: string };
export type Page<T> = {
  content: T[];
  totalPages: number;
  totalElements: number;
};
export type Cart = { cartId: number; products: Product[]; totalPrice: number };
export type Saved = { productId: number; productName: string; price: number };
export type Address = {
  addressId: number;
  building: string;
  street: string;
  city: string;
  state: string;
  country: string;
  pincode: string;
};
export type Review = {
  id: number;
  rating: number;
  comment: string;
  productId: number;
  name: string;
  visible: boolean;
};
export type Order = {
  orderId: number;
  orderStatus: string;
  deliveryAddress: string;
  totalAmount: number;
  couponCode?: string;
  couponDiscount: number;
  orderItems: {
    name: string;
    quantity: number;
    productId: number;
    unitPrice: number;
  }[];
  payment: { method: string; status: string };
};
export type Case = {
  id: number;
  productId: number;
  units: number;
  state: string;
  reason: string;
  refund?: string;
  amount?: number;
};
export type Dispatch = {
  id: number;
  status: string;
  method: string;
  payment: string;
  total: number;
  address: string;
  items: { name: string; units: number }[];
};
export type Values = Record<string, string>;
