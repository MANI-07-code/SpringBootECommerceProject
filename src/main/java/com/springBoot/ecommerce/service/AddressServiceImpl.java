package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Exceptions.ResourceNotFoundException;
import com.springBoot.ecommerce.Repository.AddressRepository;
import com.springBoot.ecommerce.model.Address;
import com.springBoot.ecommerce.payload.AddressDTO;
import com.springBoot.ecommerce.model.User;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@org.springframework.transaction.annotation.Transactional
public class AddressServiceImpl implements AddressService {
    @Autowired
    ModelMapper modelMapper;

    @Autowired
    AddressRepository addressRepository;

    @Autowired
    com.springBoot.ecommerce.util.AuthUtil auth;
    private Address owned(Long id) {
        return addressRepository.findById(id)
                .filter(a -> a.getUser().getUserId().equals(auth.loggedInUserId()))
                .orElseThrow(() -> new ResourceNotFoundException("Address","addressId",id));
    }

    @Override
    public AddressDTO createAddress(AddressDTO addressDTO, User user) {
        Address address = modelMapper.map(addressDTO,Address.class);
        address.setAddressId(null);
        address.setUser(user);
        Address savedAddress = addressRepository.save(address);
        return modelMapper.map(savedAddress,AddressDTO.class);

    }

    @Override
    public List<AddressDTO> getAllAddresses() {

        List<Address> addressList = addressRepository.findAll();
        if(addressList.size() == 0){
            throw new APIException("Address are not found");
        }
        List<AddressDTO> addressDTOList = addressList.stream()
                .map(address -> {
                    AddressDTO addressDTO = modelMapper.map(address,AddressDTO.class);
                    return addressDTO;
                }).toList();
        return addressDTOList;
    }

    @Override
    public AddressDTO getAddressById(Long addressId) {

        Address savedAddress = owned(addressId);

        AddressDTO addressDTO = modelMapper.map(savedAddress,AddressDTO.class);
        return addressDTO;
    }

    @Override
    public List<AddressDTO> getAddressesByUser(User  user) {

        List<Address> addressList = addressRepository.findByUser_UserId(user.getUserId());
        if(addressList.isEmpty()){
            throw new APIException("No addresses are available for current user ");
        }
        List<AddressDTO> addressDTOS = addressList.stream()
                .map(address -> modelMapper.map(address,AddressDTO.class)).toList();
        return addressDTOS;
    }

    @Override
    public AddressDTO updateAddressById(Long addressId, AddressDTO newAddress) {

        Address savedAddress = owned(addressId);

        newAddress.setAddressId(addressId);
        modelMapper.map(newAddress, savedAddress);

        addressRepository.save(savedAddress);

        return modelMapper.map(savedAddress, AddressDTO.class);
    }

    @Override
    public String deleteAddressById(Long addressId) {
        Address savedAddress = owned(addressId);

        addressRepository.deleteById(addressId);

        return "Address with id :"+ addressId+" was deleted successfully";
    }

}
